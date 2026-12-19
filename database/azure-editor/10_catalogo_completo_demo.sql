-- Eseguire come batch unico. Le immagini sono verificate dalla suite JavaScript locale.
SET NOCOUNT ON;
SET XACT_ABORT ON;
DECLARE @ConfermaCommit bit = 0;

IF DB_NAME() COLLATE Latin1_General_100_BIN2 <> N'AtelierDAuriaDev'
   OR COALESCE(CONVERT(int, SERVERPROPERTY('EngineEdition')), 0) <> 5
   OR COALESCE(CONVERT(sysname, SERVERPROPERTY('ServerName')), N'') COLLATE Latin1_General_100_BIN2
      NOT IN (N'ateliertest', N'ateliertest.database.windows.net')
    THROW 51500, N'Destinazione inattesa.', 1;
IF @@TRANCOUNT <> 0 OR (@@OPTIONS & 2) = 2
    THROW 51501, N'Usare una sessione dedicata in autocommit.', 1;
IF ISNULL(COL_LENGTH(N'dbo.Prodotto', N'IdProdotto'), 0) <> 255
   OR ISNULL(COL_LENGTH(N'dbo.Prodotto', N'Nome'), 0) <> 16
   OR ISNULL(COL_LENGTH(N'dbo.Prodotto', N'img'), 0) <> 100
   OR ISNULL(COL_LENGTH(N'dbo.VarianteProdotto', N'IdVariante'), 0) <> 255
   OR ISNULL(COL_LENGTH(N'dbo.VarianteProdotto', N'QuantitàDisp'), 0) <> 4
   OR OBJECT_ID(N'dbo.Abito', N'U') IS NULL OR OBJECT_ID(N'dbo.Accessorio', N'U') IS NULL
    THROW 51502, N'Schema Catalogo inatteso. Verificare con lo script 08.', 1;

DECLARE @Prodotti TABLE (
    IdProdotto varchar(255) COLLATE Latin1_General_100_BIN2_UTF8 PRIMARY KEY,
    Tipo nvarchar(12) COLLATE Latin1_General_100_BIN2 NOT NULL,
    Nome varchar(16) COLLATE Latin1_General_100_CI_AS_SC_UTF8 NOT NULL UNIQUE,
    Descrizione nvarchar(1000) NOT NULL,
    Colore nvarchar(100) NOT NULL,
    Materiale varchar(200) COLLATE Latin1_General_100_CI_AS_SC_UTF8 NOT NULL,
    Img varchar(100) COLLATE Latin1_General_100_CI_AS_SC_UTF8 NOT NULL UNIQUE,
    Prezzo decimal(19,4) NOT NULL,
    Designer varchar(255) COLLATE Latin1_General_100_CI_AS_SC_UTF8 NULL,
    Stile varchar(100) COLLATE Latin1_General_100_CI_AS_SC_UTF8 NULL,
    TipoAccessorio varchar(255) COLLATE Latin1_General_100_CI_AS_SC_UTF8 NULL
);
INSERT @Prodotti VALUES
    (N'demo-abito-ambra', N'ABITO', N'Abito Ambra', N'Abito lungo con scollo drappeggiato e gonna fluida, per cerimonie serali.', N'Bordeaux', N'Raso', N'/images/atelier/ambra.jpg', 279.00, N'Atelier d''Auria', N'Sera', NULL),
    (N'demo-abito-perla', N'ABITO', N'Abito Perla', N'Abito lungo avorio con corpetto strutturato e gonna morbida.', N'Avorio', N'Seta', N'/images/atelier/perla.jpg', 329.00, N'Atelier d''Auria', N'Cerimonia', NULL),
    (N'demo-abito-iris', N'ABITO', N'Abito Iris', N'Il monospalla e le pieghe oblique in vita accompagnano la caduta del raso fino a terra.', N'Verde petrolio', N'Raso di seta', N'/images/atelier/iris.jpg', 389.00, N'Atelier d''Auria', N'Monospalla', NULL),
    (N'demo-abito-opale', N'ABITO', N'Abito Opale', N'Midi con scollo a barca, maniche a tre quarti e cintura nello stesso tessuto.', N'Champagne', N'Crêpe', N'/images/atelier/opale.jpg', 285.00, N'Atelier d''Auria', N'Cocktail', NULL),
    (N'demo-abito-rubino', N'ABITO', N'Abito Rubino', N'Scollo quadrato, maniche aderenti e gonna ampia danno risalto alla profondità del velluto.', N'Rosso rubino', N'Velluto', N'/images/atelier/rubino.jpg', 425.00, N'Atelier d''Auria', N'Gran sera', NULL),
    (N'demo-abito-luna', N'ABITO', N'Abito Luna', N'Il collo drappeggiato incornicia le spalle, sopra una gonna lunga dalla plissettatura sottile.', N'Blu notte', N'Georgette di seta', N'/images/atelier/luna.jpg', 395.00, N'Atelier d''Auria', N'Sera', NULL),
    (N'demo-abito-salvia', N'ABITO', N'Abito Salvia', N'Organza foderata con maniche a sbuffo e gonna sotto il ginocchio, pensata per una cerimonia diurna.', N'Verde salvia', N'Organza di seta', N'/images/atelier/salvia.jpg', 340.00, N'Atelier d''Auria', N'Cerimonia', NULL),
    (N'demo-abito-grafite', N'ABITO', N'Abito Grafite', N'Tubino midi senza maniche, con cuciture sagomate che disegnano il punto vita.', N'Grigio antracite', N'Crêpe di lana', N'/images/atelier/grafite.jpg', 295.00, N'Atelier d''Auria', N'Tubino', NULL),
    (N'demo-abito-viola', N'ABITO', N'Abito Viola', N'Lo scollo a incrocio e la fusciacca sottile definiscono una linea lunga dalla mano opaca.', N'Prugna', N'Cady di seta', N'/images/atelier/viola.jpg', 375.00, N'Atelier d''Auria', N'Sera', NULL),
    (N'demo-abito-sabbia', N'ABITO', N'Abito Sabbia', N'Scollo quadrato, maniche ad aletta e gonna ad A per ricevimenti diurni.', N'Sabbia', N'Lino e seta', N'/images/atelier/sabbia.jpg', 265.00, N'Atelier d''Auria', N'Cerimonia diurna', NULL),
    (N'demo-abito-aurora', N'ABITO', N'Abito Aurora', N'Corpetto foderato e gonna lunga a strati sottili per un volume leggero e misurato.', N'Rosa antico', N'Tulle', N'/images/atelier/aurora.jpg', 460.00, N'Atelier d''Auria', N'Gran sera', NULL),
    (N'demo-abito-zaffiro', N'ABITO', N'Abito Zaffiro', N'Spalline sottili, scollo morbido e taglio in sbieco che segue il movimento.', N'Blu zaffiro', N'Raso di seta', N'/images/atelier/zaffiro.jpg', 410.00, N'Atelier d''Auria', N'Sera', NULL),
    (N'demo-abito-giada', N'ABITO', N'Abito Giada', N'Il risvolto asimmetrico dello scollo contrasta con il volume netto della gonna midi.', N'Verde smeraldo', N'Crêpe', N'/images/atelier/giada.jpg', 320.00, N'Atelier d''Auria', N'Cocktail', NULL),
    (N'demo-abito-notte', N'ABITO', N'Abito Notte', N'Scollatura a spalle scoperte con risvolto e gonna lunga che conserva la struttura del mikado.', N'Nero', N'Mikado di seta', N'/images/atelier/notte.jpg', 495.00, N'Atelier d''Auria', N'Gala', NULL),
    (N'demo-pochette-nera', N'ACCESSORIO', N'Pochette Nera', N'Pochette compatta in raso con chiusura color ottone.', N'Nero', N'Raso', N'/images/atelier/nera.jpg', 59.00, NULL, NULL, N'Pochette'),
    (N'demo-foulard-seta', N'ACCESSORIO', N'Foulard Seta', N'Foulard in seta bordeaux, leggero e morbido da abbinare a un abito da sera.', N'Bordeaux', N'Seta', N'/images/atelier/seta.jpg', 39.00, NULL, NULL, N'Foulard'),
    (N'demo-ottone', N'ACCESSORIO', N'Gocce Ottone', N'Orecchini pendenti con ovale spazzolato e goccia allungata, dalla finitura satinata.', N'Oro caldo', N'Ottone', N'/images/atelier/ottone.jpg', 48.00, NULL, NULL, N'Orecchini'),
    (N'demo-ambra-spilla', N'ACCESSORIO', N'Spilla Ambra', N'Spilla ovale con vetro sfaccettato e una cornice sottile color oro antico.', N'Ambra', N'Vetro e metallo', N'/images/atelier/ambra-spilla.jpg', 42.00, NULL, NULL, N'Spilla'),
    (N'demo-ebano', N'ACCESSORIO', N'Cintura Ebano', N'Cintura sottile in pelle liscia con fibbia ovale argentata, pensata per segnare il punto vita.', N'Nero', N'Pelle', N'/images/atelier/ebano.jpg', 68.00, NULL, NULL, N'Cintura'),
    (N'demo-rosa-stola', N'ACCESSORIO', N'Stola Rosa', N'Stola rettangolare in georgette di seta, ampia quanto basta per coprire le spalle.', N'Rosa antico', N'Georgette di seta', N'/images/atelier/rosa-stola.jpg', 85.00, NULL, NULL, N'Stola'),
    (N'demo-lino-ventaglio', N'ACCESSORIO', N'Ventaglio Lino', N'Ventaglio in lino naturale con stecche in legno chiaro e bordo lineare.', N'Beige', N'Lino e legno', N'/images/atelier/lino-ventaglio.jpg', 36.00, NULL, NULL, N'Ventaglio'),
    (N'demo-perla-collana', N'ACCESSORIO', N'Filo di Perle', N'Un filo di perle d’acqua dolce dalla forma leggermente irregolare, con chiusura dorata.', N'Avorio', N'Perle d’acqua dolce', N'/images/atelier/perla-collana.jpg', 115.00, NULL, NULL, N'Collana'),
    (N'demo-argento-cerchio', N'ACCESSORIO', N'Cerchi Argento', N'Piccoli cerchi d’argento lucido, dal profilo arrotondato e con chiusura a cerniera.', N'Argento', N'Argento 925', N'/images/atelier/argento-cerchio.jpg', 72.00, NULL, NULL, N'Orecchini'),
    (N'demo-avorio-clutch', N'ACCESSORIO', N'Clutch Avorio', N'Pochette in raso avorio dalla forma a busta, con patta ripiegata e chiusura nascosta.', N'Avorio', N'Raso', N'/images/atelier/avorio-clutch.jpg', 79.00, NULL, NULL, N'Pochette');

DECLARE @Varianti TABLE (
    IdVariante varchar(255) COLLATE Latin1_General_100_BIN2_UTF8 PRIMARY KEY,
    IdProdotto varchar(255) COLLATE Latin1_General_100_BIN2_UTF8 NOT NULL,
    Taglia nvarchar(12) COLLATE Latin1_General_100_BIN2 NOT NULL,
    Scorta int NOT NULL,
    UNIQUE (IdProdotto, Taglia)
);
INSERT @Varianti
SELECT CONCAT(p.IdProdotto, '-', t.Taglia COLLATE Latin1_General_100_BIN2_UTF8), p.IdProdotto, t.Taglia,
       CASE WHEN p.IdProdotto = 'demo-abito-opale' AND t.Taglia = 'XS' THEN 0
            WHEN p.IdProdotto = 'demo-abito-notte' AND t.Taglia = 'XXL' THEN 0
            ELSE t.Scorta END
FROM @Prodotti AS p
CROSS JOIN (VALUES ('XS', 3), ('S', 5), ('M', 8), ('L', 6), ('XL', 4), ('XXL', 2), ('UNICA', 12))
    AS t(Taglia, Scorta)
WHERE (p.Tipo = N'ABITO' AND t.Taglia <> 'UNICA')
   OR (p.Tipo = N'ACCESSORIO' AND t.Taglia = 'UNICA');

IF (SELECT COUNT(*) FROM @Prodotti WHERE Tipo = N'ABITO') <> 14
   OR (SELECT COUNT(*) FROM @Prodotti WHERE Tipo = N'ACCESSORIO') <> 10
   OR (SELECT COUNT(*) FROM @Prodotti) <> 24 OR (SELECT COUNT(*) FROM @Varianti) <> 94
    THROW 51503, N'Composizione del catalogo demo inattesa.', 1;

BEGIN TRY
    BEGIN TRANSACTION;

    -- Non associare righe preesistenti di provenienza incerta agli ID del seed.
    IF EXISTS (
        SELECT 1 FROM @Prodotti AS d
        JOIN dbo.Prodotto AS p WITH (UPDLOCK, HOLDLOCK) ON p.IdProdotto = d.IdProdotto
        WHERE p.Tipo <> d.Tipo OR p.Nome <> d.Nome
    ) OR EXISTS (
        SELECT 1 FROM @Prodotti AS d
        JOIN dbo.Prodotto AS p WITH (UPDLOCK, HOLDLOCK) ON p.Nome = d.Nome
        WHERE p.IdProdotto <> d.IdProdotto
    )
        THROW 51504, N'Conflitto tra nome o ID demo e prodotto esistente. Nessuna modifica applicata.', 1;

    INSERT dbo.Prodotto (IdProdotto, Tipo, Nome, Descrizione, Colore, Materiale, img, Prezzo, Attivo)
    SELECT IdProdotto, Tipo, Nome, Descrizione, Colore, Materiale, Img, Prezzo, 1
    FROM @Prodotti AS d
    WHERE NOT EXISTS (SELECT 1 FROM dbo.Prodotto AS p WITH (UPDLOCK, HOLDLOCK)
                      WHERE p.IdProdotto = d.IdProdotto);
    DECLARE @NuoviProdotti int = @@ROWCOUNT;

    INSERT dbo.Abito (IdProdotto, Designer, Stile)
    SELECT IdProdotto, Designer, Stile FROM @Prodotti AS d
    WHERE Tipo = N'ABITO' AND NOT EXISTS (
        SELECT 1 FROM dbo.Abito AS a WITH (UPDLOCK, HOLDLOCK) WHERE a.IdProdotto = d.IdProdotto);

    INSERT dbo.Accessorio (IdProdotto, Tipo)
    SELECT IdProdotto, TipoAccessorio FROM @Prodotti AS d
    WHERE Tipo = N'ACCESSORIO' AND NOT EXISTS (
        SELECT 1 FROM dbo.Accessorio AS a WITH (UPDLOCK, HOLDLOCK) WHERE a.IdProdotto = d.IdProdotto);

    -- La chiave prodotto/taglia preserva anche varianti preesistenti con un altro ID.
    INSERT dbo.VarianteProdotto (IdVariante, IdProdotto, Taglia, [QuantitàDisp], Attiva)
    SELECT IdVariante, IdProdotto, Taglia, Scorta, 1 FROM @Varianti AS d
    WHERE NOT EXISTS (
        SELECT 1 FROM dbo.VarianteProdotto AS v WITH (UPDLOCK, HOLDLOCK)
        WHERE v.IdProdotto = d.IdProdotto AND v.Taglia = d.Taglia);
    DECLARE @NuoveVarianti int = @@ROWCOUNT;
    DECLARE @Attivi int;

    SELECT @Attivi = COUNT(*) FROM @Prodotti AS d
    JOIN dbo.Prodotto AS p ON p.IdProdotto = d.IdProdotto WHERE p.Attivo = 1;

    IF @ConfermaCommit = 1
        COMMIT TRANSACTION;
    ELSE
        ROLLBACK TRANSACTION;

    SELECT CASE WHEN @ConfermaCommit = 1 THEN N'COMMIT' ELSE N'PROVA CON ROLLBACK' END AS Esito,
           24 AS ProdottiDemo, 14 AS Abiti, 10 AS Accessori, 94 AS VariantiDemo,
           @Attivi AS ProdottiDemoAttivi, @NuoviProdotti AS ProdottiInseriti,
           @NuoveVarianti AS VariantiInserite;
END TRY
BEGIN CATCH
    IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;
