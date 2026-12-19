-- Eseguire come batch unico. I due clienti di prova saranno eliminati solo al commit.
-- Prima di impostare i parametri leggere REINIZIALIZZAZIONE.md.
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

IF DB_NAME() COLLATE Latin1_General_100_BIN2 <> N'AtelierDAuriaDev'
   OR COALESCE(CONVERT(int, SERVERPROPERTY('EngineEdition')), 0) <> 5
   OR COALESCE(CONVERT(sysname, SERVERPROPERTY('ServerName')), N'') COLLATE Latin1_General_100_BIN2
      NOT IN (N'ateliertest', N'ateliertest.database.windows.net')
    THROW 51200, N'Destinazione inattesa: verificare server e database.', 1;
IF COALESCE(@ConfermaProva, N'') COLLATE Latin1_General_100_BIN2 <> N'PROVA RESET AtelierDAuriaDev'
   OR (@ConfermaCommit IS NOT NULL AND @ConfermaCommit COLLATE Latin1_General_100_BIN2
       <> N'COMMIT RESET AtelierDAuriaDev')
    THROW 51201, N'Conferma per la prova mancante o conferma di commit non valida.', 1;
IF @@TRANCOUNT <> 0 OR (@@OPTIONS & 2) = 2
    THROW 51202, N'Usare una sessione dedicata in autocommit.', 1;
IF COALESCE(HAS_PERMS_BY_NAME(DB_NAME(), 'DATABASE', 'VIEW DEFINITION'), 0) <> 1
    THROW 51203, N'Occorre poter verificare le definizioni e le dipendenze del database.', 1;

DECLARE @Attesi TABLE (Nome sysname PRIMARY KEY, Tipo char(2) NOT NULL, Righe bigint NULL);
INSERT @Attesi VALUES (N'UtenteRegistrato', 'U', 2), (N'Amministratore', 'U', 0), (N'Prodotto', 'U', 0),
    (N'Abito', 'U', 0), (N'Accessorio', 'U', 0), (N'VarianteProdotto', 'U', 0), (N'Carrello', 'U', 0),
    (N'RigaCarrello', 'U', 0), (N'Ordine', 'U', 0), (N'RigaOrdine', 'U', 0), (N'Appuntamento', 'U', 0),
    (N'GiacenzaProdotto', 'V', NULL), (N'InoltraOrdine', 'P', NULL),
    (N'TR_UtenteRegistrato_EmailCondivisa', 'TR', NULL), (N'TR_Amministratore_EmailCondivisa', 'TR', NULL);

SET LOCK_TIMEOUT 15000;
BEGIN TRY
    BEGIN TRANSACTION;

    -- Lock esclusivi su tutte le tabelle, incluse le testate Carrello.
    DECLARE @Nome sysname, @Righe bigint, @RigheAttese bigint, @Sql nvarchar(600);
    DECLARE tabelle CURSOR LOCAL FAST_FORWARD FOR SELECT Nome, Righe FROM @Attesi WHERE Tipo = 'U' ORDER BY Nome;
    OPEN tabelle;
    FETCH NEXT FROM tabelle INTO @Nome, @RigheAttese;
    WHILE @@FETCH_STATUS = 0
    BEGIN
        IF OBJECT_ID(N'dbo.' + @Nome, N'U') IS NULL
            THROW 51204, N'Tabella attesa mancante: confrontare il preflight.', 1;
        SET @Sql = N'SELECT @Righe = COUNT_BIG(*) FROM dbo.' + QUOTENAME(@Nome) + N' WITH (TABLOCKX, HOLDLOCK);';
        EXEC sys.sp_executesql @Sql, N'@Righe bigint OUTPUT', @Righe OUTPUT;
        IF @Righe <> @RigheAttese
            THROW 51205, N'Conteggio inatteso: nessuna tabella è stata rimossa. Ripetere il preflight.', 1;
        FETCH NEXT FROM tabelle INTO @Nome, @RigheAttese;
    END;
    CLOSE tabelle;
    DEALLOCATE tabelle;

    DECLARE @Oggetti TABLE (Id int PRIMARY KEY);
    INSERT @Oggetti SELECT o.object_id
    FROM @Attesi AS a
    -- OBJECT_ID risolve nome e tipo nel catalogo senza confrontare le collations delle due tabelle.
    JOIN sys.objects AS o ON o.object_id = OBJECT_ID(N'dbo.' + QUOTENAME(a.Nome), a.Tipo)
    WHERE o.schema_id = SCHEMA_ID(N'dbo');
    IF (SELECT COUNT(*) FROM @Oggetti) <> (SELECT COUNT(*) FROM @Attesi)
       OR EXISTS (SELECT 1 FROM sys.tables WHERE is_ms_shipped = 0
                  AND (object_id NOT IN (SELECT Id FROM @Oggetti)
                       OR temporal_type <> 0 OR is_memory_optimized = 1 OR is_external = 1
                       OR is_tracked_by_cdc = 1 OR is_replicated = 1))
       OR EXISTS (SELECT 1 FROM sys.objects WHERE schema_id = SCHEMA_ID(N'dbo') AND is_ms_shipped = 0
                  AND object_id NOT IN (SELECT Id FROM @Oggetti)
                  AND (parent_object_id NOT IN (SELECT Id FROM @Oggetti) OR type NOT IN ('C', 'D', 'F', 'PK', 'UQ')))
        THROW 51206, N'Il database non corrisponde allo schema sorgente atteso.', 1;

    IF EXISTS (SELECT 1 FROM sys.foreign_keys WHERE referenced_object_id IN (SELECT Id FROM @Oggetti)
               AND parent_object_id NOT IN (SELECT Id FROM @Oggetti))
       OR EXISTS (SELECT 1 FROM sys.foreign_keys WHERE parent_object_id IN (SELECT Id FROM @Oggetti)
                  AND referenced_object_id NOT IN (SELECT Id FROM @Oggetti))
       OR EXISTS (SELECT 1 FROM sys.sql_expression_dependencies WHERE referenced_id IN (SELECT Id FROM @Oggetti)
                  AND referencing_id NOT IN (SELECT Id FROM @Oggetti)
                  AND referencing_id NOT IN (SELECT object_id FROM sys.objects
                      WHERE parent_object_id IN (SELECT Id FROM @Oggetti) AND type IN ('C', 'D')))
       OR EXISTS (SELECT 1 FROM sys.triggers WHERE parent_id IN (SELECT Id FROM @Oggetti)
                  AND object_id NOT IN (SELECT Id FROM @Oggetti))
       OR EXISTS (SELECT 1 FROM sys.triggers WHERE parent_class = 0 AND is_disabled = 0)
       OR EXISTS (SELECT 1 FROM sys.database_permissions WHERE class = 1 AND major_id IN (SELECT Id FROM @Oggetti))
       OR EXISTS (SELECT 1 FROM sys.objects WHERE object_id IN (SELECT Id FROM @Oggetti) AND principal_id IS NOT NULL)
       OR EXISTS (SELECT 1 FROM sys.extended_properties WHERE class = 1 AND major_id IN (SELECT Id FROM @Oggetti))
       OR EXISTS (SELECT 1 FROM sys.crypt_properties WHERE class = 1 AND major_id IN (SELECT Id FROM @Oggetti))
       OR EXISTS (SELECT 1 FROM sys.change_tracking_tables WHERE object_id IN (SELECT Id FROM @Oggetti))
       OR EXISTS (SELECT 1 FROM sys.security_predicates WHERE target_object_id IN (SELECT Id FROM @Oggetti))
        THROW 51207, N'Dipendenze o metadati aggiuntivi: revisionare il piano prima della ricostruzione.', 1;

    EXEC sys.sp_executesql N'
        DROP PROCEDURE dbo.InoltraOrdine;
        DROP VIEW dbo.GiacenzaProdotto;
        DROP TABLE dbo.RigaOrdine;
        DROP TABLE dbo.RigaCarrello;
        DROP TABLE dbo.Appuntamento;
        DROP TABLE dbo.Ordine;
        DROP TABLE dbo.Carrello;
        DROP TABLE dbo.VarianteProdotto;
        DROP TABLE dbo.Abito;
        DROP TABLE dbo.Accessorio;
        DROP TABLE dbo.Prodotto;
        DROP TABLE dbo.Amministratore;
        DROP TABLE dbo.UtenteRegistrato;
    ';

    EXEC sys.sp_executesql N'CREATE TABLE dbo.UtenteRegistrato (
    IdCliente BIGINT IDENTITY(1, 1) NOT NULL,
    Email NVARCHAR(255) COLLATE Latin1_General_100_CI_AS_SC NOT NULL,
    Nome NVARCHAR(100) NOT NULL,
    Cognome NVARCHAR(100) NOT NULL,
    PasswordHash NVARCHAR(255) NOT NULL,
    DataDiNascita DATE NOT NULL,
    Indirizzo NVARCHAR(255) NOT NULL,
    PrefissoTelefonico NVARCHAR(8) NOT NULL,
    Telefono NVARCHAR(30) NOT NULL,
    Attivo BIT NOT NULL CONSTRAINT DF_UtenteRegistrato_Attivo DEFAULT (1),
    CONSTRAINT PK_UtenteRegistrato PRIMARY KEY (IdCliente),
    CONSTRAINT UQ_UtenteRegistrato_Email UNIQUE (Email),
    CONSTRAINT CK_UtenteRegistrato_Email CHECK (
        LEN(Email) > 0 AND DATALENGTH(Email) = DATALENGTH(TRIM(Email))
    ),
    CONSTRAINT CK_UtenteRegistrato_PasswordHash CHECK (PasswordHash LIKE N''$argon2id$%'')
);

CREATE TABLE dbo.Amministratore (
    CF NVARCHAR(16) NOT NULL,
    Email NVARCHAR(255) COLLATE Latin1_General_100_CI_AS_SC NOT NULL,
    Nome NVARCHAR(100) NOT NULL,
    Cognome NVARCHAR(100) NOT NULL,
    PasswordHash NVARCHAR(255) NOT NULL,
    Ruolo NVARCHAR(20) COLLATE Latin1_General_100_BIN2 NOT NULL
        CONSTRAINT DF_Amministratore_Ruolo DEFAULT (N''AMMINISTRATORE''),
    CONSTRAINT PK_Amministratore PRIMARY KEY (CF),
    CONSTRAINT UQ_Amministratore_Email UNIQUE (Email),
    CONSTRAINT CK_Amministratore_Email CHECK (
        LEN(Email) > 0 AND DATALENGTH(Email) = DATALENGTH(TRIM(Email))
    ),
    CONSTRAINT CK_Amministratore_PasswordHash CHECK (PasswordHash LIKE N''$argon2id$%''),
    CONSTRAINT CK_Amministratore_Ruolo CHECK (
        Ruolo = N''AMMINISTRATORE'' AND DATALENGTH(Ruolo) = DATALENGTH(N''AMMINISTRATORE'')
    )
);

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

CREATE TABLE dbo.Carrello (
    IdCliente BIGINT NOT NULL,
    CONSTRAINT PK_Carrello PRIMARY KEY (IdCliente),
    CONSTRAINT FK_Carrello_UtenteRegistrato FOREIGN KEY (IdCliente)
        REFERENCES dbo.UtenteRegistrato (IdCliente)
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

CREATE TABLE dbo.Ordine (
    IdOrdine BIGINT IDENTITY(1, 1) NOT NULL,
    IdCliente BIGINT NOT NULL,
    DataOrdine DATETIME2(0) NOT NULL CONSTRAINT DF_Ordine_Data DEFAULT (SYSUTCDATETIME()),
    Stato NVARCHAR(32) COLLATE Latin1_General_100_BIN2 NOT NULL CONSTRAINT DF_Ordine_Stato DEFAULT (N''CREATO''),
    Importo DECIMAL(19, 4) NOT NULL,
    Destinatario NVARCHAR(100) NOT NULL,
    Indirizzo NVARCHAR(255) NOT NULL,
    NumeroCivico NVARCHAR(20) NOT NULL,
    CAP NVARCHAR(16) NOT NULL,
    Comune NVARCHAR(100) NOT NULL,
    Provincia NVARCHAR(100) NOT NULL,
    Telefono NVARCHAR(30) NOT NULL,
    CONSTRAINT PK_Ordine PRIMARY KEY (IdOrdine),
    CONSTRAINT FK_Ordine_UtenteRegistrato FOREIGN KEY (IdCliente) REFERENCES dbo.UtenteRegistrato (IdCliente),
    CONSTRAINT CK_Ordine_Stato CHECK (
        Stato IN (N''CREATO'', N''IN_ATTESA_DI_CONFERMA'', N''CONFERMATO'', N''IN_SPEDIZIONE'', N''CHIUSO'')
        AND DATALENGTH(Stato) = DATALENGTH(TRIM(Stato))
    ),
    CONSTRAINT CK_Ordine_Importo CHECK (Importo >= 0),
    CONSTRAINT CK_Ordine_Consegna CHECK (
        LEN(TRIM(Destinatario)) > 0 AND LEN(TRIM(Indirizzo)) > 0 AND LEN(TRIM(NumeroCivico)) > 0
        AND LEN(TRIM(CAP)) > 0 AND LEN(TRIM(Comune)) > 0 AND LEN(TRIM(Provincia)) > 0
        AND LEN(TRIM(Telefono)) > 0
    )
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

CREATE TABLE dbo.Appuntamento (
    IdAppuntamento BIGINT IDENTITY(1, 1) NOT NULL,
    IdCliente BIGINT NOT NULL,
    CFAmministratore NVARCHAR(16) NULL,
    Sede NVARCHAR(100) COLLATE Latin1_General_100_CI_AS_SC NOT NULL,
    DataOra DATETIME2(0) NOT NULL,
    Nota NVARCHAR(300) NULL,
    Stato NVARCHAR(20) COLLATE Latin1_General_100_BIN2 NOT NULL
        CONSTRAINT DF_Appuntamento_Stato DEFAULT (N''CONFERMATO''),
    CONSTRAINT PK_Appuntamento PRIMARY KEY (IdAppuntamento),
    CONSTRAINT FK_Appuntamento_UtenteRegistrato FOREIGN KEY (IdCliente)
        REFERENCES dbo.UtenteRegistrato (IdCliente),
    CONSTRAINT FK_Appuntamento_Amministratore FOREIGN KEY (CFAmministratore)
        REFERENCES dbo.Amministratore (CF),
    CONSTRAINT CK_Appuntamento_Sede CHECK (
        LEN(Sede) > 0 AND DATALENGTH(Sede) = DATALENGTH(TRIM(Sede))
    ),
    CONSTRAINT CK_Appuntamento_DataOra CHECK (DATEPART(SECOND, DataOra) = 0),
    CONSTRAINT CK_Appuntamento_Stato CHECK (
        Stato IN (N''CONFERMATO'', N''ANNULLATO'') AND DATALENGTH(Stato) = DATALENGTH(TRIM(Stato))
    )
);

CREATE UNIQUE INDEX UX_Appuntamento_SedeDataOraAttiva
    ON dbo.Appuntamento (Sede, DataOra)
    WHERE Stato = N''CONFERMATO'';

CREATE INDEX IX_Appuntamento_ClienteData ON dbo.Appuntamento (IdCliente, DataOra);
CREATE INDEX IX_Appuntamento_Amministratore ON dbo.Appuntamento (CFAmministratore);
CREATE INDEX IX_Ordine_ClienteData ON dbo.Ordine (IdCliente, DataOrdine);
CREATE INDEX IX_RigaCarrello_Variante ON dbo.RigaCarrello (IdVariante);
CREATE INDEX IX_RigaOrdine_Variante ON dbo.RigaOrdine (IdVariante);

    EXEC sys.sp_executesql N''CREATE VIEW dbo.GiacenzaProdotto
AS
SELECT p.IdProdotto,
       COALESCE(SUM(CONVERT(BIGINT, v.[QuantitàDisp])), CONVERT(BIGINT, 0)) AS QuantitaTotale
FROM dbo.Prodotto AS p
LEFT JOIN dbo.VarianteProdotto AS v ON v.IdProdotto = p.IdProdotto AND v.Attiva = 1
GROUP BY p.IdProdotto;'';

    EXEC sys.sp_executesql N''CREATE TRIGGER dbo.TR_UtenteRegistrato_EmailCondivisa
ON dbo.UtenteRegistrato
AFTER INSERT, UPDATE
AS
BEGIN
    SET NOCOUNT ON;

    IF UPDATE(Email) AND EXISTS (
        SELECT 1
        FROM inserted AS i
        JOIN dbo.Amministratore AS a WITH (UPDLOCK, HOLDLOCK) ON a.Email = i.Email
    )
        THROW 51001, N''''Email già associata a un amministratore.'''', 1;
END;'';

    EXEC sys.sp_executesql N''CREATE TRIGGER dbo.TR_Amministratore_EmailCondivisa
ON dbo.Amministratore
AFTER INSERT, UPDATE
AS
BEGIN
    SET NOCOUNT ON;

    IF UPDATE(Email) AND EXISTS (
        SELECT 1
        FROM inserted AS i
        JOIN dbo.UtenteRegistrato AS u WITH (UPDLOCK, HOLDLOCK) ON u.Email = i.Email
    )
        THROW 51001, N''''Email già associata a un cliente.'''', 1;
END;'';';

    EXEC sys.sp_executesql N'CREATE PROCEDURE dbo.InoltraOrdine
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

    -- Controlli di 08_verifica_reinizializzazione.sql, eseguiti prima del commit.
    EXEC sys.sp_executesql N'DECLARE @Tabelle TABLE (Nome sysname PRIMARY KEY, Righe bigint NOT NULL);
INSERT @Tabelle VALUES (N''UtenteRegistrato'', 0), (N''Amministratore'', 0), (N''Prodotto'', 0),
    (N''Abito'', 0), (N''Accessorio'', 0), (N''VarianteProdotto'', 0), (N''Carrello'', 0),
    (N''RigaCarrello'', 0), (N''Ordine'', 0), (N''RigaOrdine'', 0), (N''Appuntamento'', 0);

IF (SELECT COUNT(*) FROM sys.tables WHERE schema_id = SCHEMA_ID(N''dbo'')) <> 11
   OR EXISTS (SELECT 1 FROM @Tabelle WHERE OBJECT_ID(N''dbo.'' + Nome, N''U'') IS NULL)
   OR (SELECT COUNT(*) FROM sys.key_constraints WHERE schema_id = SCHEMA_ID(N''dbo'') AND type = ''PK'') <> 11
   OR (SELECT COUNT(*) FROM sys.key_constraints WHERE schema_id = SCHEMA_ID(N''dbo'') AND type = ''UQ'') <> 4
   OR (SELECT COUNT(*) FROM sys.foreign_keys WHERE schema_id = SCHEMA_ID(N''dbo'')
       AND is_disabled = 0 AND is_not_trusted = 0) <> 13
   OR (SELECT COUNT(*) FROM sys.check_constraints WHERE schema_id = SCHEMA_ID(N''dbo'')
       AND is_disabled = 0 AND is_not_trusted = 0) <> 24
   OR (SELECT COUNT(*) FROM sys.default_constraints WHERE schema_id = SCHEMA_ID(N''dbo'')) <> 9
   OR OBJECT_ID(N''dbo.GiacenzaProdotto'', N''V'') IS NULL
   OR OBJECT_ID(N''dbo.InoltraOrdine'', N''P'') IS NULL
   OR (SELECT COUNT(*) FROM sys.triggers WHERE is_disabled = 0
       AND ((parent_id = OBJECT_ID(N''dbo.UtenteRegistrato'') AND name = N''TR_UtenteRegistrato_EmailCondivisa'')
           OR (parent_id = OBJECT_ID(N''dbo.Amministratore'') AND name = N''TR_Amministratore_EmailCondivisa''))) <> 2
   OR NOT EXISTS (SELECT 1 FROM sys.indexes WHERE object_id = OBJECT_ID(N''dbo.Appuntamento'')
                  AND name = N''UX_Appuntamento_SedeDataOraAttiva'' AND is_unique = 1 AND has_filter = 1
                  AND is_disabled = 0 AND filter_definition LIKE N''%CONFERMATO%'')
    THROW 51220, N''Inventario di tabelle, vincoli e oggetti inatteso.'', 1;

DECLARE @IdTestuali TABLE (Tabella sysname, Colonna sysname, PRIMARY KEY (Tabella, Colonna));
INSERT @IdTestuali VALUES (N''Prodotto'', N''IdProdotto''), (N''Abito'', N''IdProdotto''),
    (N''Accessorio'', N''IdProdotto''), (N''VarianteProdotto'', N''IdProdotto''), (N''VarianteProdotto'', N''IdVariante''),
    (N''RigaCarrello'', N''IdVariante''), (N''RigaOrdine'', N''IdVariante'');
IF EXISTS (
    SELECT 1 FROM @IdTestuali AS atteso
    WHERE NOT EXISTS (
        SELECT 1 FROM sys.columns AS c
        WHERE c.object_id = OBJECT_ID(N''dbo.'' + QUOTENAME(atteso.Tabella), N''U'')
          -- Le due colonne di nome possono ereditare collations diverse.
          AND c.name COLLATE Latin1_General_100_BIN2 = atteso.Colonna
          AND c.user_type_id = TYPE_ID(N''varchar'')
          AND c.max_length = 255 AND c.is_identity = 0 AND c.is_nullable = 0
          AND c.collation_name = N''Latin1_General_100_BIN2_UTF8''
    )
)
   OR NOT EXISTS (SELECT 1 FROM sys.columns WHERE object_id = OBJECT_ID(N''dbo.Accessorio'') AND name = N''Tipo''
       AND user_type_id = TYPE_ID(N''varchar'') AND max_length = 255 AND is_nullable = 0)
   OR NOT EXISTS (SELECT 1 FROM sys.columns WHERE object_id = OBJECT_ID(N''dbo.VarianteProdotto'') AND name = N''QuantitàDisp''
       AND user_type_id = TYPE_ID(N''int'') AND is_nullable = 0)
   OR NOT EXISTS (SELECT 1 FROM sys.columns WHERE object_id = OBJECT_ID(N''dbo.Prodotto'') AND name = N''Prezzo''
       AND user_type_id = TYPE_ID(N''decimal'') AND [precision] = 19 AND [scale] = 4 AND is_nullable = 0)
   OR NOT EXISTS (SELECT 1 FROM sys.identity_columns WHERE object_id = OBJECT_ID(N''dbo.UtenteRegistrato'')
       AND name = N''IdCliente'' AND CONVERT(bigint, seed_value) = 1 AND CONVERT(bigint, increment_value) = 1
       AND last_value IS NULL)
    THROW 51221, N''Tipi delle colonne del Catalogo e delle Vendite inattesi.'', 1;

-- Compilare i riferimenti allo schema aggiornato solo dopo le verifiche di struttura.
EXEC sys.sp_executesql N''
    IF EXISTS (SELECT 1 FROM dbo.GiacenzaProdotto)
        THROW 51222, N''''La vista di giacenza deve essere vuota.'''', 1;
'';

DECLARE @Nome sysname, @Numero bigint, @Attese bigint, @Sql nvarchar(600);
DECLARE @Risultato TABLE (Tabella sysname PRIMARY KEY, Righe bigint NOT NULL);
DECLARE tabelle CURSOR LOCAL FAST_FORWARD FOR SELECT Nome, Righe FROM @Tabelle ORDER BY Nome;
OPEN tabelle;
FETCH NEXT FROM tabelle INTO @Nome, @Attese;
WHILE @@FETCH_STATUS = 0
BEGIN
    SET @Sql = N''SELECT @Numero = COUNT_BIG(*) FROM dbo.'' + QUOTENAME(@Nome) + N'';'';
    EXEC sys.sp_executesql @Sql, N''@Numero bigint OUTPUT'', @Numero OUTPUT;
    IF @Numero <> @Attese
        THROW 51223, N''Conteggio inatteso: controllare il preflight e lo stato delle scritture.'', 1;
    INSERT @Risultato VALUES (@Nome, @Numero);
    FETCH NEXT FROM tabelle INTO @Nome, @Attese;
END;
CLOSE tabelle;
DEALLOCATE tabelle;';

    IF @ConfermaCommit IS NULL
    BEGIN
        ROLLBACK TRANSACTION;
        SELECT N'Prova riuscita: schema e dati precedenti ripristinati.' AS Esito,
               11 AS TabelleVerificate, 13 AS FKVerificate, 0 AS RigheNelloSchemaNuovo;
    END
    ELSE
    BEGIN
        COMMIT TRANSACTION;
        SELECT N'Reinizializzazione confermata.' AS Esito,
               11 AS TabelleVerificate, 13 AS FKVerificate, 0 AS Righe;
    END;
END TRY
BEGIN CATCH
    IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;
