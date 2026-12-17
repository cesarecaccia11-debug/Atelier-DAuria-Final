-- Eseguire come batch unico, dopo aver letto database/README.md.
-- Preparare nella stessa connessione #TipiAccessorio (IdProdotto BIGINT PK, Tipo NVARCHAR(255)).
-- Per impostazione iniziale la prova verifica la DDL e poi annulla la transazione.
SET ANSI_NULLS ON;
SET ANSI_PADDING ON;
SET ANSI_WARNINGS ON;
SET ARITHABORT ON;
SET CONCAT_NULL_YIELDS_NULL ON;
SET QUOTED_IDENTIFIER ON;
SET NUMERIC_ROUNDABORT OFF;
SET XACT_ABORT ON;
SET NOCOUNT ON;

DECLARE @Conferma BIT = 0;
DECLARE @DatabaseAtteso SYSNAME = NULL; -- Impostare esplicitamente il nome della copia o del database approvato.
IF @DatabaseAtteso IS NULL OR DB_NAME() <> @DatabaseAtteso
    THROW 51100, N'Impostare e verificare il nome del database atteso.', 1;
IF @@TRANCOUNT <> 0 OR (@@OPTIONS & 2) = 2
    THROW 51101, N'Usare una connessione dedicata in autocommit.', 1;

IF COL_LENGTH(N'dbo.Prodotto', N'IdProdotto') = 255
   AND COL_LENGTH(N'dbo.VarianteProdotto', N'IdVariante') = 255
   AND COL_LENGTH(N'dbo.Prodotto', N'img') = 100
   AND COL_LENGTH(N'dbo.Accessorio', N'Tipo') = 255
   AND COL_LENGTH(N'dbo.RigaCarrello', N'IdVariante') = 255
   AND COL_LENGTH(N'dbo.RigaOrdine', N'IdVariante') = 255
   AND COL_LENGTH(N'dbo.VarianteProdotto', N'QuantitàDisp') = 4
   AND OBJECT_DEFINITION(OBJECT_ID(N'dbo.InoltraOrdine')) LIKE N'%[[]QuantitàDisp]%'
BEGIN
    SELECT N'Schema già aggiornato.' AS Esito;
    RETURN;
END;

IF OBJECT_ID(N'dbo.GiacenzaProdotto', N'V') IS NULL OR OBJECT_ID(N'dbo.InoltraOrdine', N'P') IS NULL
   OR ISNULL(COLUMNPROPERTY(OBJECT_ID(N'dbo.Prodotto'), N'IdProdotto', 'IsIdentity'), 0) <> 1
   OR ISNULL(COLUMNPROPERTY(OBJECT_ID(N'dbo.VarianteProdotto'), N'IdVariante', 'IsIdentity'), 0) <> 1
   OR ISNULL(COL_LENGTH(N'dbo.Accessorio', N'Tipo'), 0) <> 24
   OR ISNULL(COL_LENGTH(N'dbo.Prodotto', N'Immagine'), 0) <> 4096
    THROW 51102, N'Lo schema non corrisponde alla versione di partenza. Confrontare il DDL.', 1;

IF OBJECT_ID(N'tempdb..#TipiAccessorio') IS NULL
    CREATE TABLE #TipiAccessorio (IdProdotto BIGINT NOT NULL PRIMARY KEY, Tipo NVARCHAR(255) NOT NULL);

BEGIN TRY
    BEGIN TRANSACTION;

    -- Bloccare le scritture sulle tabelle interessate fra preflight e conversione.
    DECLARE @Prodotti BIGINT, @Abiti BIGINT, @Accessori BIGINT, @Varianti BIGINT,
            @RigheCarrello BIGINT, @RigheOrdine BIGINT;
    SELECT @Prodotti = COUNT_BIG(*) FROM dbo.Prodotto WITH (TABLOCKX, HOLDLOCK);
    SELECT @Abiti = COUNT_BIG(*) FROM dbo.Abito WITH (TABLOCKX, HOLDLOCK);
    SELECT @Accessori = COUNT_BIG(*) FROM dbo.Accessorio WITH (TABLOCKX, HOLDLOCK);
    SELECT @Varianti = COUNT_BIG(*) FROM dbo.VarianteProdotto WITH (TABLOCKX, HOLDLOCK);
    SELECT @RigheCarrello = COUNT_BIG(*) FROM dbo.RigaCarrello WITH (TABLOCKX, HOLDLOCK);
    SELECT @RigheOrdine = COUNT_BIG(*) FROM dbo.RigaOrdine WITH (TABLOCKX, HOLDLOCK);

    IF EXISTS (
        SELECT 1 FROM sys.foreign_keys
        WHERE referenced_object_id IN (OBJECT_ID(N'dbo.Prodotto'), OBJECT_ID(N'dbo.VarianteProdotto'),
            OBJECT_ID(N'dbo.Abito'), OBJECT_ID(N'dbo.Accessorio'), OBJECT_ID(N'dbo.RigaCarrello'), OBJECT_ID(N'dbo.RigaOrdine'))
          AND name NOT IN (N'FK_Abito_Prodotto', N'FK_Accessorio_Prodotto',
            N'FK_VarianteProdotto_Prodotto', N'FK_RigaCarrello_VarianteProdotto', N'FK_RigaOrdine_VarianteProdotto')
    ) OR EXISTS (
        SELECT 1 FROM sys.sql_expression_dependencies AS d
        JOIN sys.sql_modules AS m ON m.object_id = d.referencing_id
        WHERE d.referenced_id IN (OBJECT_ID(N'dbo.Prodotto'), OBJECT_ID(N'dbo.VarianteProdotto'),
            OBJECT_ID(N'dbo.Abito'), OBJECT_ID(N'dbo.Accessorio'), OBJECT_ID(N'dbo.RigaCarrello'), OBJECT_ID(N'dbo.RigaOrdine'))
          AND d.referencing_id NOT IN (OBJECT_ID(N'dbo.GiacenzaProdotto'), OBJECT_ID(N'dbo.InoltraOrdine'))
    )
        THROW 51103, N'Dipendenza SQL aggiuntiva rilevata. Revisionare il piano prima di procedere.', 1;

    IF EXISTS (
        SELECT 1 FROM dbo.Prodotto
        WHERE DATALENGTH(CONVERT(VARCHAR(MAX), Nome COLLATE Latin1_General_100_CI_AS_SC_UTF8)) > 16
           OR DATALENGTH(CONVERT(VARCHAR(MAX), Immagine COLLATE Latin1_General_100_CI_AS_SC_UTF8)) > 100
           OR DATALENGTH(CONVERT(VARCHAR(MAX), Materiale COLLATE Latin1_General_100_CI_AS_SC_UTF8)) > 200
    ) OR EXISTS (
        SELECT 1 FROM dbo.Abito
        WHERE DATALENGTH(CONVERT(VARCHAR(MAX), Designer COLLATE Latin1_General_100_CI_AS_SC_UTF8)) > 255
           OR DATALENGTH(CONVERT(VARCHAR(MAX), Stile COLLATE Latin1_General_100_CI_AS_SC_UTF8)) > 100
    )
        THROW 51104, N'Alcuni valori superano i nuovi limiti UTF-8. Preparare una correzione approvata.', 1;

    IF EXISTS (
        SELECT 1 FROM dbo.Accessorio AS a
        FULL JOIN #TipiAccessorio AS t ON t.IdProdotto = a.IdProdotto
        WHERE a.IdProdotto IS NULL OR t.IdProdotto IS NULL OR LEN(TRIM(t.Tipo)) = 0
           OR DATALENGTH(CONVERT(VARCHAR(MAX), TRIM(t.Tipo) COLLATE Latin1_General_100_CI_AS_SC_UTF8)) > 255
    )
        THROW 51105, N'Fornire un tipo valido per ogni accessorio esistente in #TipiAccessorio.', 1;

    ALTER TABLE dbo.Abito DROP CONSTRAINT FK_Abito_Prodotto, PK_Abito, CK_Abito_Descrittivi;
    ALTER TABLE dbo.Accessorio DROP CONSTRAINT FK_Accessorio_Prodotto, PK_Accessorio,
        CK_Accessorio_Tipo, DF_Accessorio_Tipo;
    ALTER TABLE dbo.VarianteProdotto DROP CONSTRAINT FK_VarianteProdotto_Prodotto, UQ_VarianteProdotto_ProdottoTaglia;
    ALTER TABLE dbo.RigaCarrello DROP CONSTRAINT FK_RigaCarrello_VarianteProdotto, PK_RigaCarrello;
    ALTER TABLE dbo.RigaOrdine DROP CONSTRAINT FK_RigaOrdine_VarianteProdotto;
    DROP INDEX IX_RigaCarrello_Variante ON dbo.RigaCarrello;
    DROP INDEX IX_RigaOrdine_Variante ON dbo.RigaOrdine;
    ALTER TABLE dbo.VarianteProdotto DROP CONSTRAINT PK_VarianteProdotto, CK_VarianteProdotto_Quantita;
    ALTER TABLE dbo.Prodotto DROP CONSTRAINT UQ_Prodotto_IdTipo, PK_Prodotto, CK_Prodotto_Nome;

    EXEC sys.sp_rename N'dbo.Prodotto.IdProdotto', N'IdProdottoIntero', N'COLUMN';
    EXEC sys.sp_rename N'dbo.VarianteProdotto.IdVariante', N'IdVarianteIntero', N'COLUMN';
    EXEC sys.sp_rename N'dbo.Prodotto.Immagine', N'img', N'COLUMN';
    EXEC sys.sp_rename N'dbo.Accessorio.Tipo', N'TipoProdotto', N'COLUMN';
    EXEC sys.sp_rename N'dbo.VarianteProdotto.QuantitaDisponibile', N'QuantitàDisp', N'COLUMN';

    EXEC sys.sp_executesql N'
        ALTER TABLE dbo.Prodotto ADD IdProdotto VARCHAR(255) COLLATE Latin1_General_100_BIN2_UTF8 NULL,
            [QuantitàDisp] INT NULL;
        ALTER TABLE dbo.VarianteProdotto ADD IdVariante VARCHAR(255) COLLATE Latin1_General_100_BIN2_UTF8 NULL;
        ALTER TABLE dbo.Accessorio ADD Tipo VARCHAR(255) COLLATE Latin1_General_100_CI_AS_SC_UTF8 NULL;
    ';
    EXEC sys.sp_executesql N'
        UPDATE dbo.Prodotto SET IdProdotto = CONVERT(VARCHAR(255), IdProdottoIntero);
        UPDATE dbo.VarianteProdotto SET IdVariante = CONVERT(VARCHAR(255), IdVarianteIntero);
        UPDATE a SET Tipo = TRIM(t.Tipo)
        FROM dbo.Accessorio AS a JOIN #TipiAccessorio AS t ON t.IdProdotto = a.IdProdotto;

        ALTER TABLE dbo.Prodotto ALTER COLUMN IdProdotto VARCHAR(255) COLLATE Latin1_General_100_BIN2_UTF8 NOT NULL;
        ALTER TABLE dbo.VarianteProdotto ALTER COLUMN IdVariante VARCHAR(255) COLLATE Latin1_General_100_BIN2_UTF8 NOT NULL;
        ALTER TABLE dbo.Prodotto DROP COLUMN IdProdottoIntero;
        ALTER TABLE dbo.VarianteProdotto DROP COLUMN IdVarianteIntero;
        ALTER TABLE dbo.Abito ALTER COLUMN IdProdotto VARCHAR(255) COLLATE Latin1_General_100_BIN2_UTF8 NOT NULL;
        ALTER TABLE dbo.Accessorio ALTER COLUMN IdProdotto VARCHAR(255) COLLATE Latin1_General_100_BIN2_UTF8 NOT NULL;
        ALTER TABLE dbo.VarianteProdotto ALTER COLUMN IdProdotto VARCHAR(255) COLLATE Latin1_General_100_BIN2_UTF8 NOT NULL;
        ALTER TABLE dbo.RigaCarrello ALTER COLUMN IdVariante VARCHAR(255) COLLATE Latin1_General_100_BIN2_UTF8 NOT NULL;
        ALTER TABLE dbo.RigaOrdine ALTER COLUMN IdVariante VARCHAR(255) COLLATE Latin1_General_100_BIN2_UTF8 NOT NULL;
        ALTER TABLE dbo.Prodotto ALTER COLUMN Nome VARCHAR(16) COLLATE Latin1_General_100_CI_AS_SC_UTF8 NOT NULL;
        ALTER TABLE dbo.Prodotto ALTER COLUMN Materiale VARCHAR(200) COLLATE Latin1_General_100_CI_AS_SC_UTF8 NULL;
        ALTER TABLE dbo.Prodotto ALTER COLUMN img VARCHAR(100) COLLATE Latin1_General_100_CI_AS_SC_UTF8 NULL;
        ALTER TABLE dbo.Abito ALTER COLUMN Designer VARCHAR(255) COLLATE Latin1_General_100_CI_AS_SC_UTF8 NOT NULL;
        ALTER TABLE dbo.Abito ALTER COLUMN Stile VARCHAR(100) COLLATE Latin1_General_100_CI_AS_SC_UTF8 NOT NULL;
        ALTER TABLE dbo.Accessorio ALTER COLUMN Tipo VARCHAR(255) COLLATE Latin1_General_100_CI_AS_SC_UTF8 NOT NULL;

        ALTER TABLE dbo.Prodotto ADD CONSTRAINT PK_Prodotto PRIMARY KEY (IdProdotto),
            CONSTRAINT UQ_Prodotto_IdTipo UNIQUE (IdProdotto, Tipo),
            CONSTRAINT CK_Prodotto_Nome CHECK (LEN(TRIM(Nome)) > 0);
        ALTER TABLE dbo.Abito WITH CHECK ADD CONSTRAINT PK_Abito PRIMARY KEY (IdProdotto),
            CONSTRAINT FK_Abito_Prodotto FOREIGN KEY (IdProdotto) REFERENCES dbo.Prodotto (IdProdotto),
            CONSTRAINT FK_Abito_ProdottoTipo FOREIGN KEY (IdProdotto, Tipo) REFERENCES dbo.Prodotto (IdProdotto, Tipo),
            CONSTRAINT CK_Abito_Descrittivi CHECK (LEN(TRIM(Designer)) > 0 AND LEN(TRIM(Stile)) > 0);
        ALTER TABLE dbo.Accessorio WITH CHECK ADD CONSTRAINT PK_Accessorio PRIMARY KEY (IdProdotto),
            CONSTRAINT FK_Accessorio_Prodotto FOREIGN KEY (IdProdotto) REFERENCES dbo.Prodotto (IdProdotto),
            CONSTRAINT FK_Accessorio_ProdottoTipo FOREIGN KEY (IdProdotto, TipoProdotto)
                REFERENCES dbo.Prodotto (IdProdotto, Tipo),
            CONSTRAINT DF_Accessorio_TipoProdotto DEFAULT (N''ACCESSORIO'') FOR TipoProdotto,
            CONSTRAINT CK_Accessorio_TipoProdotto CHECK (
                TipoProdotto = N''ACCESSORIO'' AND DATALENGTH(TipoProdotto) = DATALENGTH(N''ACCESSORIO'')),
            CONSTRAINT CK_Accessorio_Tipo CHECK (LEN(TRIM(Tipo)) > 0);
        ALTER TABLE dbo.VarianteProdotto WITH CHECK ADD CONSTRAINT PK_VarianteProdotto PRIMARY KEY (IdVariante),
            CONSTRAINT FK_VarianteProdotto_Prodotto FOREIGN KEY (IdProdotto) REFERENCES dbo.Prodotto (IdProdotto),
            CONSTRAINT UQ_VarianteProdotto_ProdottoTaglia UNIQUE (IdProdotto, Taglia),
            CONSTRAINT CK_VarianteProdotto_Quantita CHECK ([QuantitàDisp] >= 0);
        ALTER TABLE dbo.RigaCarrello WITH CHECK ADD CONSTRAINT PK_RigaCarrello PRIMARY KEY (IdCliente, IdVariante),
            CONSTRAINT FK_RigaCarrello_VarianteProdotto FOREIGN KEY (IdVariante) REFERENCES dbo.VarianteProdotto (IdVariante);
        ALTER TABLE dbo.RigaOrdine WITH CHECK ADD CONSTRAINT FK_RigaOrdine_VarianteProdotto FOREIGN KEY (IdVariante)
            REFERENCES dbo.VarianteProdotto (IdVariante);
        CREATE INDEX IX_RigaCarrello_Variante ON dbo.RigaCarrello (IdVariante);
        CREATE INDEX IX_RigaOrdine_Variante ON dbo.RigaOrdine (IdVariante);
    ';

    EXEC sys.sp_executesql N'ALTER VIEW dbo.GiacenzaProdotto
    AS
    SELECT p.IdProdotto,
           COALESCE(SUM(CONVERT(BIGINT, v.[QuantitàDisp])), CONVERT(BIGINT, 0)) AS QuantitaTotale
    FROM dbo.Prodotto AS p
    LEFT JOIN dbo.VarianteProdotto AS v ON v.IdProdotto = p.IdProdotto AND v.Attiva = 1
    GROUP BY p.IdProdotto;';

    -- La procedura di checkout viene sostituita nella stessa transazione.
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

    IF @Prodotti <> (SELECT COUNT_BIG(*) FROM dbo.Prodotto)
       OR @Abiti <> (SELECT COUNT_BIG(*) FROM dbo.Abito)
       OR @Accessori <> (SELECT COUNT_BIG(*) FROM dbo.Accessorio)
       OR @Varianti <> (SELECT COUNT_BIG(*) FROM dbo.VarianteProdotto)
       OR @RigheCarrello <> (SELECT COUNT_BIG(*) FROM dbo.RigaCarrello)
       OR @RigheOrdine <> (SELECT COUNT_BIG(*) FROM dbo.RigaOrdine)
        THROW 51106, N'Il conteggio delle righe è cambiato durante la migrazione.', 1;

    IF @Conferma = 1
    BEGIN
        COMMIT TRANSACTION;
        SELECT N'Migrazione confermata.' AS Esito;
    END
    ELSE
    BEGIN
        ROLLBACK TRANSACTION;
        SELECT N'Verifica completata, transazione annullata.' AS Esito;
    END;
END TRY
BEGIN CATCH
    IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;
