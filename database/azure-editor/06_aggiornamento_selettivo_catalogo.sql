-- Un solo batch. Consultare AGGIORNAMENTO-SELETTIVO.md prima di cambiare i parametri.
SET ANSI_NULLS ON;
SET ANSI_PADDING ON;
SET ANSI_WARNINGS ON;
SET ARITHABORT ON;
SET CONCAT_NULL_YIELDS_NULL ON;
SET QUOTED_IDENTIFIER ON;
SET NUMERIC_ROUNDABORT OFF;
SET XACT_ABORT ON;
SET NOCOUNT ON;

DECLARE @ConfermaProva nvarchar(80) = NULL;
DECLARE @ConfermaCommit nvarchar(80) = NULL;
DECLARE @RiferimentoRecupero nvarchar(128) = NULL;

IF DB_NAME() COLLATE Latin1_General_100_BIN2 <> N'AtelierDAuriaDev'
   OR COALESCE(CONVERT(int, SERVERPROPERTY('EngineEdition')), 0) <> 5
   OR COALESCE(CONVERT(sysname, SERVERPROPERTY('ServerName')), N'') COLLATE Latin1_General_100_BIN2
      NOT IN (N'ateliertest', N'ateliertest.database.windows.net')
    THROW 51300, N'Destinazione inattesa: verificare server e database.', 1;
IF COALESCE(@ConfermaProva, N'') COLLATE Latin1_General_100_BIN2 <> N'PROVA CATALOGO AtelierDAuriaDev'
   OR NULLIF(TRIM(@RiferimentoRecupero), N'') IS NULL
   OR (@ConfermaCommit IS NOT NULL AND @ConfermaCommit COLLATE Latin1_General_100_BIN2 <> N'COMMIT CATALOGO AtelierDAuriaDev')
    THROW 51301, N'Conferma DDL o riferimento al recupero verificato mancanti o non validi.', 1;
IF @@TRANCOUNT <> 0 OR (@@OPTIONS & 2) = 2
   OR COALESCE(HAS_PERMS_BY_NAME(DB_NAME(), 'DATABASE', 'VIEW DEFINITION'), 0) <> 1
    THROW 51302, N'Usare una sessione dedicata in autocommit con visibilità dei metadati.', 1;

DECLARE @Tabelle TABLE (Nome sysname PRIMARY KEY, Righe bigint NOT NULL, Ricrea bit NOT NULL, IdPrima int NULL);
INSERT @Tabelle (Nome, Righe, Ricrea) VALUES
    (N'UtenteRegistrato', 2, 0), (N'Amministratore', 0, 0), (N'Appuntamento', 0, 0),
    (N'Carrello', 0, 0), (N'Ordine', 0, 0), (N'Prodotto', 0, 1),
    (N'Abito', 0, 1), (N'Accessorio', 0, 1), (N'VarianteProdotto', 0, 1),
    (N'RigaCarrello', 0, 1), (N'RigaOrdine', 0, 1);

DECLARE @Chiavi TABLE (
    Nome sysname NOT NULL, Figlia sysname NOT NULL, Padre sysname NOT NULL,
    ColonneFiglia nvarchar(128) NOT NULL, ColonnePadre nvarchar(128) NOT NULL,
    PresentePrima bit NOT NULL, PresenteDopo bit NOT NULL
);
INSERT @Chiavi VALUES
    (N'FK_Appuntamento_UtenteRegistrato', N'Appuntamento', N'UtenteRegistrato', N'IdCliente', N'IdCliente', 1, 1),
    (N'FK_Appuntamento_Amministratore', N'Appuntamento', N'Amministratore', N'CFAmministratore', N'CF', 1, 1),
    (N'FK_Carrello_UtenteRegistrato', N'Carrello', N'UtenteRegistrato', N'IdCliente', N'IdCliente', 1, 1),
    (N'FK_Ordine_UtenteRegistrato', N'Ordine', N'UtenteRegistrato', N'IdCliente', N'IdCliente', 1, 1),
    (N'FK_Abito_Prodotto', N'Abito', N'Prodotto', N'IdProdotto,Tipo', N'IdProdotto,Tipo', 1, 0),
    (N'FK_Abito_Prodotto', N'Abito', N'Prodotto', N'IdProdotto', N'IdProdotto', 0, 1),
    (N'FK_Abito_ProdottoTipo', N'Abito', N'Prodotto', N'IdProdotto,Tipo', N'IdProdotto,Tipo', 0, 1),
    (N'FK_Accessorio_Prodotto', N'Accessorio', N'Prodotto', N'IdProdotto,Tipo', N'IdProdotto,Tipo', 1, 0),
    (N'FK_Accessorio_Prodotto', N'Accessorio', N'Prodotto', N'IdProdotto', N'IdProdotto', 0, 1),
    (N'FK_Accessorio_ProdottoTipo', N'Accessorio', N'Prodotto', N'IdProdotto,TipoProdotto', N'IdProdotto,Tipo', 0, 1),
    (N'FK_VarianteProdotto_Prodotto', N'VarianteProdotto', N'Prodotto', N'IdProdotto', N'IdProdotto', 1, 1),
    (N'FK_RigaCarrello_Carrello', N'RigaCarrello', N'Carrello', N'IdCliente', N'IdCliente', 1, 1),
    (N'FK_RigaCarrello_VarianteProdotto', N'RigaCarrello', N'VarianteProdotto', N'IdVariante', N'IdVariante', 1, 1),
    (N'FK_RigaOrdine_Ordine', N'RigaOrdine', N'Ordine', N'IdOrdine', N'IdOrdine', 1, 1),
    (N'FK_RigaOrdine_VarianteProdotto', N'RigaOrdine', N'VarianteProdotto', N'IdVariante', N'IdVariante', 1, 1);

DECLARE @ChiaviEffettive nvarchar(max) = N'
    SELECT f.name, OBJECT_NAME(f.parent_object_id), OBJECT_NAME(f.referenced_object_id),
           STRING_AGG(COL_NAME(c.parent_object_id, c.parent_column_id), N'','')
               WITHIN GROUP (ORDER BY c.constraint_column_id),
           STRING_AGG(COL_NAME(c.referenced_object_id, c.referenced_column_id), N'','')
               WITHIN GROUP (ORDER BY c.constraint_column_id)
    FROM sys.foreign_keys AS f
    JOIN sys.foreign_key_columns AS c ON c.constraint_object_id = f.object_id
    WHERE f.schema_id = SCHEMA_ID(N''dbo'') AND OBJECT_SCHEMA_NAME(f.referenced_object_id) = N''dbo''
      AND f.is_disabled = 0 AND f.is_not_trusted = 0 AND f.is_not_for_replication = 0
      AND f.delete_referential_action = 0 AND f.update_referential_action = 0
    GROUP BY f.object_id, f.name, f.parent_object_id, f.referenced_object_id;';
DECLARE @Verificate TABLE (
    Nome sysname, Figlia sysname, Padre sysname, ColonneFiglia nvarchar(128), ColonnePadre nvarchar(128)
);

DECLARE @ColonneId TABLE (Tabella sysname, Colonna sysname, EraIdentity bit, PRIMARY KEY (Tabella, Colonna));
INSERT @ColonneId VALUES (N'Prodotto', N'IdProdotto', 1), (N'Abito', N'IdProdotto', 0),
    (N'Accessorio', N'IdProdotto', 0), (N'VarianteProdotto', N'IdProdotto', 0),
    (N'VarianteProdotto', N'IdVariante', 1), (N'RigaCarrello', N'IdVariante', 0), (N'RigaOrdine', N'IdVariante', 0);

SET LOCK_TIMEOUT 15000;
BEGIN TRY
    BEGIN TRANSACTION;

    UPDATE @Tabelle SET IdPrima = OBJECT_ID(N'dbo.' + Nome, N'U');
    IF EXISTS (SELECT 1 FROM @Tabelle WHERE IdPrima IS NULL)
       OR (SELECT COUNT(*) FROM sys.tables WHERE schema_id = SCHEMA_ID(N'dbo')) <> 11
        THROW 51303, N'Inventario delle tabelle inatteso.', 1;

    DECLARE @Nome sysname, @Attese bigint, @Righe bigint, @Sql nvarchar(600);
    DECLARE tabelle CURSOR LOCAL FAST_FORWARD FOR SELECT Nome, Righe FROM @Tabelle ORDER BY Nome;
    OPEN tabelle;
    FETCH NEXT FROM tabelle INTO @Nome, @Attese;
    WHILE @@FETCH_STATUS = 0
    BEGIN
        SET @Sql = N'SELECT @Righe = COUNT_BIG(*) FROM dbo.' + QUOTENAME(@Nome) + N' WITH (TABLOCKX, HOLDLOCK);';
        EXEC sys.sp_executesql @Sql, N'@Righe bigint OUTPUT', @Righe OUTPUT;
        IF @Righe <> @Attese
            THROW 51304, N'Conteggio inatteso: aggiornamento annullato.', 1;
        FETCH NEXT FROM tabelle INTO @Nome, @Attese;
    END;
    CLOSE tabelle;
    DEALLOCATE tabelle;

    DECLARE @Vista int = OBJECT_ID(N'dbo.GiacenzaProdotto', N'V');
    DECLARE @Procedura int = OBJECT_ID(N'dbo.InoltraOrdine', N'P');
    DECLARE @TriggerClienti int = OBJECT_ID(N'dbo.TR_UtenteRegistrato_EmailCondivisa', N'TR');
    DECLARE @TriggerAdmin int = OBJECT_ID(N'dbo.TR_Amministratore_EmailCondivisa', N'TR');
    IF @Vista IS NULL OR @Procedura IS NULL OR @TriggerClienti IS NULL OR @TriggerAdmin IS NULL
       OR EXISTS (SELECT 1 FROM (VALUES (@TriggerClienti, OBJECT_ID(N'dbo.UtenteRegistrato')),
                                       (@TriggerAdmin, OBJECT_ID(N'dbo.Amministratore'))) AS a (Id, Padre)
          WHERE NOT EXISTS (SELECT 1 FROM sys.triggers AS t
                            WHERE t.object_id = a.Id AND t.parent_id = a.Padre AND t.is_disabled = 0))
       OR NOT EXISTS (SELECT 1 FROM sys.indexes WHERE object_id = OBJECT_ID(N'dbo.Appuntamento')
                      AND name = N'UX_Appuntamento_SedeDataOraAttiva' AND is_unique = 1 AND is_disabled = 0
                      AND has_filter = 1 AND filter_definition LIKE N'%CONFERMATO%')
       OR EXISTS (SELECT Tabella, Colonna, EraIdentity FROM @ColonneId
                  EXCEPT SELECT t.Nome, c.name, c.is_identity FROM sys.columns AS c
                  JOIN @Tabelle AS t ON t.IdPrima = c.object_id
                  WHERE c.system_type_id = TYPE_ID(N'bigint') AND c.is_nullable = 0)
        THROW 51305, N'Lo schema di partenza non corrisponde al modello BIGINT atteso.', 1;

    INSERT @Verificate EXEC sys.sp_executesql @ChiaviEffettive;
    IF (SELECT COUNT(*) FROM sys.foreign_keys WHERE schema_id = SCHEMA_ID(N'dbo')) <> 11
       OR (SELECT COUNT(*) FROM @Verificate) <> 11
       OR EXISTS (SELECT Nome, Figlia, Padre, ColonneFiglia, ColonnePadre FROM @Chiavi WHERE PresentePrima = 1
                  EXCEPT SELECT Nome, Figlia, Padre, ColonneFiglia, ColonnePadre FROM @Verificate)
       OR EXISTS (SELECT 1 FROM sys.foreign_keys WHERE schema_id <> SCHEMA_ID(N'dbo')
                  AND referenced_object_id IN (SELECT IdPrima FROM @Tabelle WHERE Ricrea = 1))
        THROW 51306, N'Le chiavi esterne di partenza divergono dal modello atteso.', 1;

    DECLARE @DaRicreare TABLE (Id int PRIMARY KEY);
    INSERT @DaRicreare SELECT IdPrima FROM @Tabelle WHERE Ricrea = 1;
    DECLARE @ColonnePrima TABLE (Tabella sysname PRIMARY KEY, Colonne nvarchar(300));
    INSERT @ColonnePrima VALUES
        (N'Prodotto', N'IdProdotto,Tipo,Nome,Descrizione,Colore,Materiale,Immagine,Prezzo,Attivo'),
        (N'Abito', N'IdProdotto,Tipo,Designer,Stile'), (N'Accessorio', N'IdProdotto,Tipo'),
        (N'VarianteProdotto', N'IdVariante,IdProdotto,Taglia,QuantitaDisponibile,Attiva'),
        (N'RigaCarrello', N'IdCliente,IdVariante,Quantita'),
        (N'RigaOrdine', N'IdOrdine,NumeroRiga,IdVariante,Quantita,PrezzoAcquisto');
    IF EXISTS (SELECT Tabella, Colonne FROM @ColonnePrima
               EXCEPT SELECT t.Nome, STRING_AGG(c.name, N',') WITHIN GROUP (ORDER BY c.column_id)
                      FROM @Tabelle AS t JOIN sys.columns AS c ON c.object_id = t.IdPrima
                      WHERE t.Ricrea = 1 GROUP BY t.Nome)
       OR EXISTS (SELECT 1 FROM sys.columns WHERE object_id IN (SELECT Id FROM @DaRicreare)
                  AND (is_computed = 1 OR is_hidden = 1 OR encryption_type IS NOT NULL))
        THROW 51311, N'Colonne sorgente divergenti: confrontare il preflight.', 1;

    IF EXISTS (SELECT 1 FROM sys.sql_expression_dependencies WHERE referenced_id IN (SELECT Id FROM @DaRicreare)
               AND referencing_id NOT IN (@Vista, @Procedura)
               AND referencing_id NOT IN (SELECT object_id FROM sys.objects
                   WHERE parent_object_id IN (SELECT Id FROM @DaRicreare) AND type IN ('C', 'D')))
       OR EXISTS (SELECT 1 FROM sys.triggers WHERE (parent_class = 0 AND is_disabled = 0)
                  OR parent_id IN (SELECT Id FROM @DaRicreare))
       OR EXISTS (SELECT 1 FROM sys.database_permissions WHERE class = 1 AND major_id IN (SELECT Id FROM @DaRicreare))
       OR EXISTS (SELECT 1 FROM sys.extended_properties WHERE class = 1 AND major_id IN (SELECT Id FROM @DaRicreare))
       OR EXISTS (SELECT 1 FROM sys.objects WHERE object_id IN (SELECT Id FROM @DaRicreare) AND principal_id IS NOT NULL)
       OR EXISTS (SELECT 1 FROM sys.tables WHERE object_id IN (SELECT Id FROM @DaRicreare)
                  AND (temporal_type <> 0 OR is_tracked_by_cdc = 1 OR is_memory_optimized = 1
                       OR is_replicated = 1 OR is_external = 1))
       OR EXISTS (SELECT 1 FROM sys.change_tracking_tables WHERE object_id IN (SELECT Id FROM @DaRicreare))
       OR EXISTS (SELECT 1 FROM sys.security_predicates WHERE target_object_id IN (SELECT Id FROM @DaRicreare))
       OR EXISTS (SELECT 1 FROM sys.crypt_properties WHERE class = 1 AND major_id IN (@Vista, @Procedura))
       OR EXISTS (SELECT 1 FROM sys.indexes WHERE object_id = @Vista AND index_id > 0)
       OR EXISTS (SELECT 1 FROM sys.sql_modules WHERE object_id IN (@Vista, @Procedura)
                  AND (definition IS NULL OR is_schema_bound = 1 OR execute_as_principal_id IS NOT NULL))
        THROW 51307, N'Dipendenza o metadati aggiuntivi: confrontare il preflight e fermarsi.', 1;

    DECLARE @VincoliAttesi TABLE (Nome sysname PRIMARY KEY);
    INSERT @VincoliAttesi VALUES
        (N'PK_Prodotto'), (N'UQ_Prodotto_IdTipo'), (N'DF_Prodotto_Attivo'),
        (N'CK_Prodotto_Tipo'), (N'CK_Prodotto_Nome'), (N'CK_Prodotto_Prezzo'),
        (N'PK_Abito'), (N'DF_Abito_Tipo'), (N'CK_Abito_Tipo'), (N'CK_Abito_Descrittivi'),
        (N'PK_Accessorio'), (N'DF_Accessorio_Tipo'), (N'CK_Accessorio_Tipo'),
        (N'PK_VarianteProdotto'), (N'UQ_VarianteProdotto_ProdottoTaglia'), (N'DF_VarianteProdotto_Attiva'),
        (N'CK_VarianteProdotto_Taglia'), (N'CK_VarianteProdotto_Quantita'), (N'PK_RigaCarrello'),
        (N'CK_RigaCarrello_Quantita'), (N'PK_RigaOrdine'), (N'CK_RigaOrdine_NumeroRiga'),
        (N'CK_RigaOrdine_Quantita'), (N'CK_RigaOrdine_Prezzo');
    IF (SELECT COUNT(*) FROM sys.objects WHERE parent_object_id IN (SELECT Id FROM @DaRicreare)
        AND type <> 'F') <> (SELECT COUNT(*) FROM @VincoliAttesi)
       OR EXISTS (SELECT Nome FROM @VincoliAttesi EXCEPT SELECT name FROM sys.objects
                  WHERE parent_object_id IN (SELECT Id FROM @DaRicreare) AND type IN ('PK', 'UQ', 'D', 'C'))
       OR EXISTS (SELECT 1 FROM sys.check_constraints WHERE parent_object_id IN (SELECT Id FROM @DaRicreare)
                  AND (is_disabled = 1 OR is_not_trusted = 1))
       OR (SELECT COUNT(*) FROM sys.indexes WHERE
               (object_id = OBJECT_ID(N'dbo.RigaCarrello') AND name = N'IX_RigaCarrello_Variante')
               OR (object_id = OBJECT_ID(N'dbo.RigaOrdine') AND name = N'IX_RigaOrdine_Variante')) <> 2
       OR EXISTS (SELECT 1 FROM sys.indexes WHERE object_id IN (SELECT Id FROM @DaRicreare)
                  AND (is_disabled = 1 OR (index_id > 0 AND is_primary_key = 0 AND is_unique_constraint = 0
                       AND NOT ((object_id = OBJECT_ID(N'dbo.RigaCarrello') AND name = N'IX_RigaCarrello_Variante')
                             OR (object_id = OBJECT_ID(N'dbo.RigaOrdine') AND name = N'IX_RigaOrdine_Variante')))))
       OR EXISTS (SELECT 1 FROM sys.stats WHERE object_id IN (SELECT Id FROM @DaRicreare) AND user_created = 1)
        THROW 51308, N'Vincoli o indici sorgente inattesi: controllare il preflight.', 1;

    -- DROP, CREATE e ALTER sono compilati in batch distinti nella stessa transazione.
    EXEC sys.sp_executesql N'
        DROP TABLE dbo.RigaOrdine;
        DROP TABLE dbo.RigaCarrello;
        DROP TABLE dbo.VarianteProdotto;
        DROP TABLE dbo.Abito;
        DROP TABLE dbo.Accessorio;
        DROP TABLE dbo.Prodotto;';

    EXEC sys.sp_executesql N'
CREATE TABLE dbo.Prodotto (
    IdProdotto VARCHAR(255) COLLATE Latin1_General_100_BIN2_UTF8 NOT NULL,
    Tipo NVARCHAR(12) COLLATE Latin1_General_100_BIN2 NOT NULL,
    Nome VARCHAR(16) COLLATE Latin1_General_100_CI_AS_SC_UTF8 NOT NULL,
    Descrizione NVARCHAR(1000) NULL,
    Colore NVARCHAR(100) NULL,
    Materiale VARCHAR(200) COLLATE Latin1_General_100_CI_AS_SC_UTF8 NULL,
    img VARCHAR(100) COLLATE Latin1_General_100_CI_AS_SC_UTF8 NULL,
    [QuantitàDisp] INT NULL,
    Prezzo DECIMAL(19, 4) NOT NULL,
    Attivo BIT NOT NULL CONSTRAINT DF_Prodotto_Attivo DEFAULT (1),
    CONSTRAINT PK_Prodotto PRIMARY KEY (IdProdotto),
    CONSTRAINT UQ_Prodotto_IdTipo UNIQUE (IdProdotto, Tipo),
    CONSTRAINT CK_Prodotto_Tipo CHECK (
        Tipo IN (N''ABITO'', N''ACCESSORIO'') AND DATALENGTH(Tipo) = DATALENGTH(TRIM(Tipo))
    ),
    CONSTRAINT CK_Prodotto_Nome CHECK (LEN(TRIM(Nome)) > 0),
    CONSTRAINT CK_Prodotto_Prezzo CHECK (Prezzo >= 0)
);

CREATE TABLE dbo.Abito (
    IdProdotto VARCHAR(255) COLLATE Latin1_General_100_BIN2_UTF8 NOT NULL,
    Tipo NVARCHAR(12) COLLATE Latin1_General_100_BIN2 NOT NULL CONSTRAINT DF_Abito_Tipo DEFAULT (N''ABITO''),
    Designer VARCHAR(255) COLLATE Latin1_General_100_CI_AS_SC_UTF8 NOT NULL,
    Stile VARCHAR(100) COLLATE Latin1_General_100_CI_AS_SC_UTF8 NOT NULL,
    CONSTRAINT PK_Abito PRIMARY KEY (IdProdotto),
    CONSTRAINT FK_Abito_Prodotto FOREIGN KEY (IdProdotto) REFERENCES dbo.Prodotto (IdProdotto),
    CONSTRAINT FK_Abito_ProdottoTipo FOREIGN KEY (IdProdotto, Tipo) REFERENCES dbo.Prodotto (IdProdotto, Tipo),
    CONSTRAINT CK_Abito_Tipo CHECK (Tipo = N''ABITO'' AND DATALENGTH(Tipo) = DATALENGTH(N''ABITO'')),
    CONSTRAINT CK_Abito_Descrittivi CHECK (LEN(TRIM(Designer)) > 0 AND LEN(TRIM(Stile)) > 0)
);

CREATE TABLE dbo.Accessorio (
    IdProdotto VARCHAR(255) COLLATE Latin1_General_100_BIN2_UTF8 NOT NULL,
    TipoProdotto NVARCHAR(12) COLLATE Latin1_General_100_BIN2 NOT NULL
        CONSTRAINT DF_Accessorio_TipoProdotto DEFAULT (N''ACCESSORIO''),
    Tipo VARCHAR(255) COLLATE Latin1_General_100_CI_AS_SC_UTF8 NOT NULL,
    CONSTRAINT PK_Accessorio PRIMARY KEY (IdProdotto),
    CONSTRAINT FK_Accessorio_Prodotto FOREIGN KEY (IdProdotto) REFERENCES dbo.Prodotto (IdProdotto),
    CONSTRAINT FK_Accessorio_ProdottoTipo FOREIGN KEY (IdProdotto, TipoProdotto) REFERENCES dbo.Prodotto (IdProdotto, Tipo),
    CONSTRAINT CK_Accessorio_TipoProdotto CHECK (
        TipoProdotto = N''ACCESSORIO'' AND DATALENGTH(TipoProdotto) = DATALENGTH(N''ACCESSORIO'')
    ),
    CONSTRAINT CK_Accessorio_Tipo CHECK (LEN(TRIM(Tipo)) > 0)
);

CREATE TABLE dbo.VarianteProdotto (
    IdVariante VARCHAR(255) COLLATE Latin1_General_100_BIN2_UTF8 NOT NULL,
    IdProdotto VARCHAR(255) COLLATE Latin1_General_100_BIN2_UTF8 NOT NULL,
    Taglia NVARCHAR(12) COLLATE Latin1_General_100_BIN2 NOT NULL,
    [QuantitàDisp] INT NOT NULL,
    Attiva BIT NOT NULL CONSTRAINT DF_VarianteProdotto_Attiva DEFAULT (1),
    CONSTRAINT PK_VarianteProdotto PRIMARY KEY (IdVariante),
    CONSTRAINT FK_VarianteProdotto_Prodotto FOREIGN KEY (IdProdotto) REFERENCES dbo.Prodotto (IdProdotto),
    CONSTRAINT UQ_VarianteProdotto_ProdottoTaglia UNIQUE (IdProdotto, Taglia),
    CONSTRAINT CK_VarianteProdotto_Taglia CHECK (
        Taglia IN (N''XS'', N''S'', N''M'', N''L'', N''XL'', N''XXL'', N''UNICA'')
        AND DATALENGTH(Taglia) = DATALENGTH(TRIM(Taglia))
    ),
    CONSTRAINT CK_VarianteProdotto_Quantita CHECK ([QuantitàDisp] >= 0)
);

CREATE TABLE dbo.RigaCarrello (
    IdCliente BIGINT NOT NULL,
    IdVariante VARCHAR(255) COLLATE Latin1_General_100_BIN2_UTF8 NOT NULL,
    Quantita INT NOT NULL,
    CONSTRAINT PK_RigaCarrello PRIMARY KEY (IdCliente, IdVariante),
    CONSTRAINT FK_RigaCarrello_Carrello FOREIGN KEY (IdCliente) REFERENCES dbo.Carrello (IdCliente),
    CONSTRAINT FK_RigaCarrello_VarianteProdotto FOREIGN KEY (IdVariante)
        REFERENCES dbo.VarianteProdotto (IdVariante),
    CONSTRAINT CK_RigaCarrello_Quantita CHECK (Quantita > 0)
);

CREATE TABLE dbo.RigaOrdine (
    IdOrdine BIGINT NOT NULL,
    NumeroRiga INT NOT NULL,
    IdVariante VARCHAR(255) COLLATE Latin1_General_100_BIN2_UTF8 NOT NULL,
    Quantita INT NOT NULL,
    PrezzoAcquisto DECIMAL(19, 4) NOT NULL,
    CONSTRAINT PK_RigaOrdine PRIMARY KEY (IdOrdine, NumeroRiga),
    CONSTRAINT FK_RigaOrdine_Ordine FOREIGN KEY (IdOrdine) REFERENCES dbo.Ordine (IdOrdine),
    CONSTRAINT FK_RigaOrdine_VarianteProdotto FOREIGN KEY (IdVariante)
        REFERENCES dbo.VarianteProdotto (IdVariante),
    CONSTRAINT CK_RigaOrdine_NumeroRiga CHECK (NumeroRiga > 0),
    CONSTRAINT CK_RigaOrdine_Quantita CHECK (Quantita > 0),
    CONSTRAINT CK_RigaOrdine_Prezzo CHECK (PrezzoAcquisto >= 0)
);

CREATE INDEX IX_RigaCarrello_Variante ON dbo.RigaCarrello (IdVariante);

CREATE INDEX IX_RigaOrdine_Variante ON dbo.RigaOrdine (IdVariante);';

    EXEC sys.sp_executesql N'ALTER VIEW dbo.GiacenzaProdotto
AS
SELECT p.IdProdotto,
       COALESCE(SUM(CONVERT(BIGINT, v.[QuantitàDisp])), CONVERT(BIGINT, 0)) AS QuantitaTotale
FROM dbo.Prodotto AS p
LEFT JOIN dbo.VarianteProdotto AS v ON v.IdProdotto = p.IdProdotto AND v.Attiva = 1
GROUP BY p.IdProdotto;';

    EXEC sys.sp_executesql N'ALTER PROCEDURE dbo.InoltraOrdine
    @IdCliente BIGINT,
    @Destinatario NVARCHAR(MAX),
    @Indirizzo NVARCHAR(MAX),
    @NumeroCivico NVARCHAR(MAX),
    @CAP NVARCHAR(MAX),
    @Comune NVARCHAR(MAX),
    @Provincia NVARCHAR(MAX),
    @Telefono NVARCHAR(MAX)
AS
BEGIN
    SET NOCOUNT ON;

    IF @@TRANCOUNT <> 0 OR (@@OPTIONS & 2) = 2
        THROW 51002, N''Il checkout richiede una connessione in autocommit.'', 1;

    SET XACT_ABORT ON;

    IF EXISTS (
        SELECT 1
        FROM (VALUES
            (@Destinatario, 100), (@Indirizzo, 255), (@NumeroCivico, 20),
            (@CAP, 16), (@Comune, 100), (@Provincia, 100), (@Telefono, 30)
        ) AS Consegna (Campo, LunghezzaMassima)
        WHERE Campo IS NULL OR LEN(TRIM(Campo)) = 0
           OR DATALENGTH(TRIM(Campo)) > 2 * LunghezzaMassima
    )
        THROW 51003, N''Dati di consegna incompleti o troppo lunghi.'', 1;

    DECLARE @Righe TABLE (
        IdVariante VARCHAR(255) COLLATE Latin1_General_100_BIN2_UTF8 NOT NULL PRIMARY KEY,
        Quantita INT NOT NULL,
        PrezzoUnitario DECIMAL(19, 4) NOT NULL,
        QuantitaVendibile INT NOT NULL
    );
    DECLARE @IdOrdine BIGINT;
    DECLARE @IdVarianteNonDisponibile VARCHAR(255);
    DECLARE @QuantitaDisponibile INT;

    BEGIN TRY
        BEGIN TRANSACTION;

        IF NOT EXISTS (
            SELECT 1
            FROM dbo.UtenteRegistrato WITH (HOLDLOCK)
            WHERE IdCliente = @IdCliente AND Attivo = 1
        )
            THROW 51004, N''Cliente inesistente o disattivato.'', 1;

        IF NOT EXISTS (
            SELECT 1
            FROM dbo.Carrello WITH (UPDLOCK, HOLDLOCK)
            WHERE IdCliente = @IdCliente
        )
            THROW 51005, N''Il carrello è vuoto.'', 1;

        INSERT INTO @Righe (IdVariante, Quantita, PrezzoUnitario, QuantitaVendibile)
        SELECT r.IdVariante, r.Quantita, p.Prezzo,
               CASE WHEN p.Attivo = 1 AND v.Attiva = 1 THEN v.[QuantitàDisp] ELSE 0 END
        FROM dbo.RigaCarrello AS r WITH (UPDLOCK, HOLDLOCK)
        JOIN dbo.VarianteProdotto AS v WITH (UPDLOCK, HOLDLOCK) ON v.IdVariante = r.IdVariante
        JOIN dbo.Prodotto AS p WITH (HOLDLOCK) ON p.IdProdotto = v.IdProdotto
        WHERE r.IdCliente = @IdCliente;

        DECLARE @NumeroRighe INT = @@ROWCOUNT;
        IF @NumeroRighe = 0
            THROW 51005, N''Il carrello è vuoto.'', 1;

        SELECT TOP (1) @IdVarianteNonDisponibile = IdVariante,
                       @QuantitaDisponibile = QuantitaVendibile
        FROM @Righe
        WHERE Quantita > QuantitaVendibile
        ORDER BY IdVariante;

        IF @IdVarianteNonDisponibile IS NOT NULL
        BEGIN
            ROLLBACK TRANSACTION;
            SELECT CONVERT(BIGINT, NULL) AS IdOrdine,
                   @IdVarianteNonDisponibile AS IdVarianteNonDisponibile,
                   @QuantitaDisponibile AS QuantitaDisponibile;
            RETURN;
        END;

        UPDATE v
        SET [QuantitàDisp] = v.[QuantitàDisp] - r.Quantita
        FROM dbo.VarianteProdotto AS v
        JOIN @Righe AS r ON r.IdVariante = v.IdVariante
        WHERE v.[QuantitàDisp] >= r.Quantita;

        IF @@ROWCOUNT <> @NumeroRighe
            THROW 51006, N''La disponibilità è cambiata durante il checkout.'', 1;

        INSERT INTO dbo.Ordine (IdCliente, Importo, Destinatario, Indirizzo, NumeroCivico,
                                CAP, Comune, Provincia, Telefono)
        SELECT @IdCliente, SUM(PrezzoUnitario * Quantita), TRIM(@Destinatario),
               TRIM(@Indirizzo), TRIM(@NumeroCivico), TRIM(@CAP), TRIM(@Comune),
               TRIM(@Provincia), TRIM(@Telefono)
        FROM @Righe;

        SET @IdOrdine = CONVERT(BIGINT, SCOPE_IDENTITY());

        INSERT INTO dbo.RigaOrdine (IdOrdine, NumeroRiga, IdVariante, Quantita, PrezzoAcquisto)
        SELECT @IdOrdine, ROW_NUMBER() OVER (ORDER BY IdVariante), IdVariante, Quantita, PrezzoUnitario
        FROM @Righe;

        -- La pulizia del carrello diventa visibile con lo stesso commit dell''ordine.
        DELETE FROM dbo.RigaCarrello WHERE IdCliente = @IdCliente;

        COMMIT TRANSACTION;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0
            ROLLBACK TRANSACTION;
        THROW;
    END CATCH;

    SELECT @IdOrdine AS IdOrdine,
           CONVERT(VARCHAR(255), NULL) AS IdVarianteNonDisponibile,
           CONVERT(INT, NULL) AS QuantitaDisponibile;
END;';

    IF EXISTS (SELECT 1 FROM @Tabelle WHERE Ricrea = 0 AND COALESCE(OBJECT_ID(N'dbo.' + Nome, N'U'), 0) <> IdPrima)
       OR COALESCE(OBJECT_ID(N'dbo.TR_UtenteRegistrato_EmailCondivisa', N'TR'), 0) <> @TriggerClienti
       OR COALESCE(OBJECT_ID(N'dbo.TR_Amministratore_EmailCondivisa', N'TR'), 0) <> @TriggerAdmin
       OR COALESCE(OBJECT_ID(N'dbo.GiacenzaProdotto', N'V'), 0) <> @Vista
       OR COALESCE(OBJECT_ID(N'dbo.InoltraOrdine', N'P'), 0) <> @Procedura
       OR EXISTS (SELECT Tabella, Colonna FROM @ColonneId
                  EXCEPT SELECT OBJECT_NAME(c.object_id), c.name FROM sys.columns AS c
                  WHERE OBJECT_SCHEMA_NAME(c.object_id) = N'dbo' AND c.user_type_id = TYPE_ID(N'varchar')
                    AND c.max_length = 255 AND c.is_identity = 0 AND c.is_nullable = 0
                    AND c.collation_name = N'Latin1_General_100_BIN2_UTF8')
        THROW 51309, N'Oggetti stabili o tipi finali inattesi.', 1;

    DELETE FROM @Verificate;
    INSERT @Verificate EXEC sys.sp_executesql @ChiaviEffettive;
    IF (SELECT COUNT(*) FROM sys.foreign_keys WHERE schema_id = SCHEMA_ID(N'dbo')) <> 13
       OR (SELECT COUNT(*) FROM @Verificate) <> 13
       OR EXISTS (SELECT Nome, Figlia, Padre, ColonneFiglia, ColonnePadre FROM @Chiavi WHERE PresenteDopo = 1
                  EXCEPT SELECT Nome, Figlia, Padre, ColonneFiglia, ColonnePadre FROM @Verificate)
        THROW 51310, N'Le 13 chiavi esterne finali non corrispondono allo schema approvato.', 1;

    IF @ConfermaCommit IS NULL
    BEGIN
        ROLLBACK TRANSACTION;
        SELECT N'Prova riuscita, transazione annullata.' AS Esito, 13 AS FKVerificatePrimaDelRollback;
    END
    ELSE
    BEGIN
        COMMIT TRANSACTION;
        SELECT N'Aggiornamento selettivo confermato.' AS Esito, 13 AS FKVerificate;
    END;
END TRY
BEGIN CATCH
    IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;
