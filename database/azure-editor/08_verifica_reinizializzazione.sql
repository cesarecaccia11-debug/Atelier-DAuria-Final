-- Eseguire subito dopo il commit della reinizializzazione, prima del provisioning e della riapertura delle scritture.
-- Controlli in sola lettura: restituisce soltanto metadati e conteggi.
SET NOCOUNT ON;

IF DB_NAME() COLLATE Latin1_General_100_BIN2 <> N'AtelierDAuriaDev'
   OR COALESCE(CONVERT(int, SERVERPROPERTY('EngineEdition')), 0) <> 5
   OR COALESCE(CONVERT(sysname, SERVERPROPERTY('ServerName')), N'') COLLATE Latin1_General_100_BIN2
      NOT IN (N'ateliertest', N'ateliertest.database.windows.net')
    THROW 51200, N'Destinazione inattesa: verificare server e database.', 1;

DECLARE @Tabelle TABLE (Nome sysname PRIMARY KEY, Righe bigint NOT NULL);
INSERT @Tabelle VALUES (N'UtenteRegistrato', 0), (N'Amministratore', 0), (N'Prodotto', 0),
    (N'Abito', 0), (N'Accessorio', 0), (N'VarianteProdotto', 0), (N'Carrello', 0),
    (N'RigaCarrello', 0), (N'Ordine', 0), (N'RigaOrdine', 0), (N'Appuntamento', 0);

IF (SELECT COUNT(*) FROM sys.tables WHERE schema_id = SCHEMA_ID(N'dbo')) <> 11
   OR EXISTS (SELECT 1 FROM @Tabelle WHERE OBJECT_ID(N'dbo.' + Nome, N'U') IS NULL)
   OR (SELECT COUNT(*) FROM sys.key_constraints WHERE schema_id = SCHEMA_ID(N'dbo') AND type = 'PK') <> 11
   OR (SELECT COUNT(*) FROM sys.key_constraints WHERE schema_id = SCHEMA_ID(N'dbo') AND type = 'UQ') <> 4
   OR (SELECT COUNT(*) FROM sys.foreign_keys WHERE schema_id = SCHEMA_ID(N'dbo')
       AND is_disabled = 0 AND is_not_trusted = 0) <> 13
   OR (SELECT COUNT(*) FROM sys.check_constraints WHERE schema_id = SCHEMA_ID(N'dbo')
       AND is_disabled = 0 AND is_not_trusted = 0) <> 24
   OR (SELECT COUNT(*) FROM sys.default_constraints WHERE schema_id = SCHEMA_ID(N'dbo')) <> 9
   OR OBJECT_ID(N'dbo.GiacenzaProdotto', N'V') IS NULL
   OR OBJECT_ID(N'dbo.InoltraOrdine', N'P') IS NULL
   OR (SELECT COUNT(*) FROM sys.triggers WHERE is_disabled = 0
       AND ((parent_id = OBJECT_ID(N'dbo.UtenteRegistrato') AND name = N'TR_UtenteRegistrato_EmailCondivisa')
           OR (parent_id = OBJECT_ID(N'dbo.Amministratore') AND name = N'TR_Amministratore_EmailCondivisa'))) <> 2
   OR NOT EXISTS (SELECT 1 FROM sys.indexes WHERE object_id = OBJECT_ID(N'dbo.Appuntamento')
                  AND name = N'UX_Appuntamento_SedeDataOraAttiva' AND is_unique = 1 AND has_filter = 1
                  AND is_disabled = 0 AND filter_definition LIKE N'%CONFERMATO%')
    THROW 51220, N'Inventario di tabelle, vincoli e oggetti inatteso.', 1;

DECLARE @IdTestuali TABLE (Tabella sysname, Colonna sysname, PRIMARY KEY (Tabella, Colonna));
INSERT @IdTestuali VALUES (N'Prodotto', N'IdProdotto'), (N'Abito', N'IdProdotto'),
    (N'Accessorio', N'IdProdotto'), (N'VarianteProdotto', N'IdProdotto'), (N'VarianteProdotto', N'IdVariante'),
    (N'RigaCarrello', N'IdVariante'), (N'RigaOrdine', N'IdVariante');
IF EXISTS (
    SELECT 1 FROM @IdTestuali AS atteso
    WHERE NOT EXISTS (
        SELECT 1 FROM sys.columns AS c
        WHERE c.object_id = OBJECT_ID(N'dbo.' + QUOTENAME(atteso.Tabella), N'U')
          -- Le due colonne di nome possono ereditare collations diverse.
          AND c.name COLLATE Latin1_General_100_BIN2 = atteso.Colonna
          AND c.user_type_id = TYPE_ID(N'varchar')
          AND c.max_length = 255 AND c.is_identity = 0 AND c.is_nullable = 0
          AND c.collation_name = N'Latin1_General_100_BIN2_UTF8'
    )
)
   OR NOT EXISTS (SELECT 1 FROM sys.columns WHERE object_id = OBJECT_ID(N'dbo.Accessorio') AND name = N'Tipo'
       AND user_type_id = TYPE_ID(N'varchar') AND max_length = 255 AND is_nullable = 0)
   OR NOT EXISTS (SELECT 1 FROM sys.columns WHERE object_id = OBJECT_ID(N'dbo.VarianteProdotto') AND name = N'QuantitàDisp'
       AND user_type_id = TYPE_ID(N'int') AND is_nullable = 0)
   OR NOT EXISTS (SELECT 1 FROM sys.columns WHERE object_id = OBJECT_ID(N'dbo.Prodotto') AND name = N'Prezzo'
       AND user_type_id = TYPE_ID(N'decimal') AND [precision] = 19 AND [scale] = 4 AND is_nullable = 0)
   OR NOT EXISTS (SELECT 1 FROM sys.identity_columns WHERE object_id = OBJECT_ID(N'dbo.UtenteRegistrato')
       AND name = N'IdCliente' AND CONVERT(bigint, seed_value) = 1 AND CONVERT(bigint, increment_value) = 1
       AND last_value IS NULL)
    THROW 51221, N'Tipi delle colonne del Catalogo e delle Vendite inattesi.', 1;

-- Compilare i riferimenti allo schema aggiornato solo dopo le verifiche di struttura.
EXEC sys.sp_executesql N'
    IF EXISTS (SELECT 1 FROM dbo.GiacenzaProdotto)
        THROW 51222, N''La vista di giacenza deve essere vuota.'', 1;
';

DECLARE @Nome sysname, @Numero bigint, @Attese bigint, @Sql nvarchar(600);
DECLARE @Risultato TABLE (Tabella sysname PRIMARY KEY, Righe bigint NOT NULL);
DECLARE tabelle CURSOR LOCAL FAST_FORWARD FOR SELECT Nome, Righe FROM @Tabelle ORDER BY Nome;
OPEN tabelle;
FETCH NEXT FROM tabelle INTO @Nome, @Attese;
WHILE @@FETCH_STATUS = 0
BEGIN
    SET @Sql = N'SELECT @Numero = COUNT_BIG(*) FROM dbo.' + QUOTENAME(@Nome) + N';';
    EXEC sys.sp_executesql @Sql, N'@Numero bigint OUTPUT', @Numero OUTPUT;
    IF @Numero <> @Attese
        THROW 51223, N'Conteggio inatteso: controllare il preflight e lo stato delle scritture.', 1;
    INSERT @Risultato VALUES (@Nome, @Numero);
    FETCH NEXT FROM tabelle INTO @Nome, @Attese;
END;
CLOSE tabelle;
DEALLOCATE tabelle;

SELECT DB_NAME() AS DatabaseVerificato, Tabella, Righe, 13 AS FKVerificate,
       N'Pronto per il provisioning e la registrazione.' AS Esito
FROM @Risultato ORDER BY Tabella;
