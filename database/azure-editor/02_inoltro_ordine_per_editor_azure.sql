SET ANSI_NULLS ON;
SET QUOTED_IDENTIFIER ON;

-- Copia per editor query Azure: non richiede GO.
IF DB_NAME() <> N'AtelierDAuriaDev'
    THROW 51090, N'Database errato: aprire AtelierDAuriaDev prima di procedere.', 1;
IF OBJECT_ID(N'dbo.Ordine', N'U') IS NULL OR OBJECT_ID(N'dbo.RigaOrdine', N'U') IS NULL
    THROW 51092, N'Installare prima lo schema delle tabelle.', 1;
IF OBJECT_ID(N'dbo.InoltraOrdine', N'P') IS NOT NULL
    THROW 51093, N'Procedura gia presente: non eseguire due volte.', 1;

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

SELECT DB_NAME() AS DatabaseCorrente,
       OBJECT_ID(N'dbo.InoltraOrdine', N'P') AS IdProceduraCheckout;
