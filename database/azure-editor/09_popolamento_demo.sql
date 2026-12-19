-- Eseguire come batch unico dopo la verifica dello schema 08 e prima della demo.
-- Impostare @ConfermaCommit = 1 solo quando si desidera conservare i prodotti di prova.
SET NOCOUNT ON;
SET XACT_ABORT ON;
DECLARE @ConfermaCommit bit = 0;

IF DB_NAME() COLLATE Latin1_General_100_BIN2 <> N'AtelierDAuriaDev'
   OR COALESCE(CONVERT(int, SERVERPROPERTY('EngineEdition')), 0) <> 5
   OR COALESCE(CONVERT(sysname, SERVERPROPERTY('ServerName')), N'') COLLATE Latin1_General_100_BIN2
      NOT IN (N'ateliertest', N'ateliertest.database.windows.net')
    THROW 51400, N'Destinazione inattesa.', 1;
IF @@TRANCOUNT <> 0 OR (@@OPTIONS & 2) = 2
    THROW 51401, N'Usare una sessione dedicata in autocommit.', 1;
IF ISNULL(COL_LENGTH(N'dbo.Prodotto', N'IdProdotto'), 0) <> 255
   OR ISNULL(COL_LENGTH(N'dbo.VarianteProdotto', N'IdVariante'), 0) <> 255
   OR ISNULL(COL_LENGTH(N'dbo.VarianteProdotto', N'QuantitàDisp'), 0) <> 4
   OR ISNULL(COL_LENGTH(N'dbo.Prodotto', N'img'), 0) <> 100
    THROW 51402, N'Lo schema non corrisponde alla versione definitiva.', 1;

DECLARE @Prodotti TABLE (
    IdProdotto varchar(255) COLLATE Latin1_General_100_BIN2_UTF8 PRIMARY KEY,
    Tipo nvarchar(12) COLLATE Latin1_General_100_BIN2 NOT NULL,
    Nome nvarchar(16) NOT NULL,
    Descrizione nvarchar(1000) NOT NULL,
    Colore nvarchar(100) NOT NULL,
    Materiale nvarchar(200) NOT NULL,
    Img nvarchar(100) NOT NULL,
    Prezzo decimal(19,4) NOT NULL,
    Designer nvarchar(255) NULL,
    Stile nvarchar(100) NULL,
    TipoAccessorio nvarchar(255) NULL
);
INSERT @Prodotti VALUES
    ('demo-abito-ambra', N'ABITO', N'Abito Ambra',
     N'Abito lungo con scollo drappeggiato e gonna fluida, per cerimonie serali.',
     N'Bordeaux', N'Raso', N'/images/atelier/ambra.jpg', 279.00, N'Atelier d''Auria', N'Sera', NULL),
    ('demo-abito-perla', N'ABITO', N'Abito Perla',
     N'Abito lungo avorio con corpetto strutturato e gonna morbida.',
     N'Avorio', N'Seta', N'/images/atelier/perla.jpg', 329.00, N'Atelier d''Auria', N'Cerimonia', NULL),
    ('demo-pochette-nera', N'ACCESSORIO', N'Pochette Nera',
     N'Pochette compatta in raso con chiusura color ottone.',
     N'Nero', N'Raso', N'/images/atelier/nera.jpg', 59.00, NULL, NULL, N'Pochette'),
    ('demo-foulard-seta', N'ACCESSORIO', N'Foulard Seta',
     N'Foulard in seta bordeaux, leggero e morbido da abbinare a un abito da sera.',
     N'Bordeaux', N'Seta', N'/images/atelier/seta.jpg', 39.00, NULL, NULL, N'Foulard');

BEGIN TRY
    BEGIN TRANSACTION;

    -- Il lock sul range delle PK demo serializza esecuzioni concorrenti.
    DECLARE @Presenti int;
    SELECT @Presenti = COUNT(*)
    FROM @Prodotti AS d JOIN dbo.Prodotto AS p WITH (UPDLOCK, HOLDLOCK) ON p.IdProdotto = d.IdProdotto;
    IF @Presenti <> 0
    BEGIN
        IF @Presenti <> 4 OR EXISTS (
            SELECT 1 FROM @Prodotti AS d JOIN dbo.Prodotto AS p ON p.IdProdotto = d.IdProdotto
            WHERE p.Tipo <> d.Tipo
               OR p.Nome COLLATE Latin1_General_100_CI_AS_SC_UTF8
                  <> d.Nome COLLATE Latin1_General_100_CI_AS_SC_UTF8
        )
            THROW 51403, N'Identificativi demo occupati o catalogo parziale. Nessuna modifica applicata.', 1;
        ROLLBACK TRANSACTION;
        SELECT N'Catalogo demo già presente. Nessuna modifica applicata.' AS Esito;
        RETURN;
    END;

    INSERT dbo.Prodotto (IdProdotto, Tipo, Nome, Descrizione, Colore, Materiale, img, Prezzo)
    SELECT IdProdotto, Tipo, Nome, Descrizione, Colore, Materiale, Img, Prezzo
    FROM @Prodotti;

    INSERT dbo.Abito (IdProdotto, Designer, Stile)
    SELECT IdProdotto, Designer, Stile FROM @Prodotti WHERE Tipo = N'ABITO';
    INSERT dbo.Accessorio (IdProdotto, Tipo)
    SELECT IdProdotto, TipoAccessorio FROM @Prodotti WHERE Tipo = N'ACCESSORIO';

    INSERT dbo.VarianteProdotto (IdVariante, IdProdotto, Taglia, [QuantitàDisp])
    SELECT d.IdProdotto + '-' + t.Taglia COLLATE Latin1_General_100_BIN2_UTF8,
           d.IdProdotto, t.Taglia, t.Scorta
    FROM @Prodotti AS d
    CROSS JOIN (VALUES ('XS', 3), ('S', 5), ('M', 8), ('L', 6), ('XL', 4), ('XXL', 2), ('UNICA', 12))
        AS t(Taglia, Scorta)
    WHERE (d.Tipo = N'ABITO' AND t.Taglia <> 'UNICA')
       OR (d.Tipo = N'ACCESSORIO' AND t.Taglia = 'UNICA');

    IF @ConfermaCommit = 1
    BEGIN
        COMMIT TRANSACTION;
        SELECT N'Catalogo demo inserito.' AS Esito, 4 AS Prodotti, 14 AS Varianti;
    END
    ELSE
    BEGIN
        ROLLBACK TRANSACTION;
        SELECT N'Prova riuscita con rollback.' AS Esito, 4 AS Prodotti, 14 AS Varianti;
    END;
END TRY
BEGIN CATCH
    IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;
