-- Inventario in sola lettura. Non seleziona clienti, credenziali o hash.
SET NOCOUNT ON;

SELECT CONVERT(sysname, SERVERPROPERTY('ServerName')) AS ServerLogico,
       CONVERT(int, SERVERPROPERTY('EngineEdition')) AS EngineEdition,
       DB_NAME() AS DatabaseCorrente;

IF DB_NAME() COLLATE Latin1_General_100_BIN2 <> N'AtelierDAuriaDev'
   OR COALESCE(CONVERT(int, SERVERPROPERTY('EngineEdition')), 0) <> 5
   OR COALESCE(CONVERT(sysname, SERVERPROPERTY('ServerName')), N'') COLLATE Latin1_General_100_BIN2
      NOT IN (N'ateliertest', N'ateliertest.database.windows.net')
    THROW 51200, N'Destinazione inattesa: verificare server e database.', 1;

DECLARE @Tabelle TABLE (Nome sysname PRIMARY KEY);
INSERT @Tabelle VALUES (N'UtenteRegistrato'), (N'Amministratore'), (N'Prodotto'), (N'Abito'),
    (N'Accessorio'), (N'VarianteProdotto'), (N'Carrello'), (N'RigaCarrello'), (N'Ordine'),
    (N'RigaOrdine'), (N'Appuntamento');

SELECT SCHEMA_NAME(t.schema_id) AS [Schema], t.name AS Tabella,
       t.temporal_type_desc, t.is_memory_optimized, t.is_external
FROM sys.tables AS t
ORDER BY [Schema], Tabella;

SELECT t.name AS Tabella, c.column_id, c.name AS Colonna, TYPE_NAME(c.user_type_id) AS Tipo,
       c.max_length, c.precision, c.scale, c.is_nullable, c.collation_name, c.is_identity,
       ic.seed_value, ic.increment_value, ic.last_value AS UltimoIdentity
FROM sys.columns AS c
JOIN sys.tables AS t ON t.object_id = c.object_id
-- Il catalogo Azure può usare una collation diversa da quella di @Tabelle.
JOIN @Tabelle AS a ON t.object_id = OBJECT_ID(N'dbo.' + QUOTENAME(a.Nome), N'U')
LEFT JOIN sys.identity_columns AS ic ON ic.object_id = c.object_id AND ic.column_id = c.column_id
WHERE t.schema_id = SCHEMA_ID(N'dbo')
ORDER BY t.name, c.column_id;

SELECT t.name AS Tabella, i.name AS Indice, i.type_desc, i.is_primary_key, i.is_unique_constraint,
       i.is_unique, i.is_disabled, i.filter_definition, k.key_ordinal, k.is_included_column, c.name AS Colonna
FROM sys.indexes AS i
JOIN sys.tables AS t ON t.object_id = i.object_id
JOIN @Tabelle AS a ON t.object_id = OBJECT_ID(N'dbo.' + QUOTENAME(a.Nome), N'U')
LEFT JOIN sys.index_columns AS k ON k.object_id = i.object_id AND k.index_id = i.index_id
LEFT JOIN sys.columns AS c ON c.object_id = k.object_id AND c.column_id = k.column_id
WHERE t.schema_id = SCHEMA_ID(N'dbo') AND i.index_id > 0
ORDER BY t.name, i.name, k.key_ordinal, c.name;

SELECT OBJECT_SCHEMA_NAME(f.parent_object_id) AS SchemaFiglia, OBJECT_NAME(f.parent_object_id) AS Figlia,
       f.name AS ChiaveEsterna, OBJECT_SCHEMA_NAME(f.referenced_object_id) AS SchemaPadre,
       OBJECT_NAME(f.referenced_object_id) AS Padre, f.is_disabled, f.is_not_trusted,
       COL_NAME(k.parent_object_id, k.parent_column_id) AS ColonnaFiglia,
       COL_NAME(k.referenced_object_id, k.referenced_column_id) AS ColonnaPadre
FROM sys.foreign_keys AS f
JOIN sys.foreign_key_columns AS k ON k.constraint_object_id = f.object_id
ORDER BY SchemaFiglia, Figlia, ChiaveEsterna, k.constraint_column_id;

SELECT OBJECT_NAME(parent_object_id) AS Tabella, name AS Vincolo, definition, is_disabled, is_not_trusted
FROM sys.check_constraints WHERE schema_id = SCHEMA_ID(N'dbo') ORDER BY Tabella, Vincolo;
SELECT OBJECT_NAME(parent_object_id) AS Tabella, name AS Vincolo, definition
FROM sys.default_constraints WHERE schema_id = SCHEMA_ID(N'dbo') ORDER BY Tabella, Vincolo;

SELECT OBJECT_SCHEMA_NAME(d.referencing_id) AS SchemaOrigine, OBJECT_NAME(d.referencing_id) AS OggettoOrigine,
       d.referenced_server_name, d.referenced_database_name, d.referenced_schema_name, d.referenced_entity_name,
       d.is_schema_bound_reference
FROM sys.sql_expression_dependencies AS d
ORDER BY SchemaOrigine, OggettoOrigine, d.referenced_entity_name;

SELECT SCHEMA_NAME(o.schema_id) AS [Schema], o.name AS Oggetto, o.type_desc,
       tr.is_disabled AS TriggerDisabilitato,
       CONVERT(bit, CASE WHEN m.definition IS NULL THEN 0 ELSE 1 END) AS DefinizioneVisibile,
       CASE WHEN m.definition IS NOT NULL THEN
           CONVERT(varchar(64), HASHBYTES('SHA2_256', m.definition), 2)
       END AS ImprontaDefinizione
FROM sys.objects AS o
LEFT JOIN sys.sql_modules AS m ON m.object_id = o.object_id
LEFT JOIN sys.triggers AS tr ON tr.object_id = o.object_id
WHERE o.is_ms_shipped = 0 AND o.type IN ('V', 'P', 'TR', 'FN', 'IF', 'TF', 'SN')
ORDER BY [Schema], Oggetto;

SELECT OBJECT_SCHEMA_NAME(p.major_id) AS [Schema], OBJECT_NAME(p.major_id) AS Oggetto,
       p.minor_id AS IdColonna, p.permission_name, p.state_desc
FROM sys.database_permissions AS p
WHERE p.class = 1
ORDER BY [Schema], Oggetto, IdColonna, p.permission_name;

DECLARE @Conteggi TABLE (Tabella sysname PRIMARY KEY, Righe bigint NULL, Attese bigint NOT NULL);
INSERT @Conteggi (Tabella, Attese) SELECT Nome, CASE WHEN Nome = N'UtenteRegistrato' THEN 2 ELSE 0 END
FROM @Tabelle;
DECLARE @Nome sysname, @Numero bigint, @Sql nvarchar(600);
DECLARE tabelle CURSOR LOCAL FAST_FORWARD FOR SELECT Nome FROM @Tabelle ORDER BY Nome;
OPEN tabelle;
FETCH NEXT FROM tabelle INTO @Nome;
WHILE @@FETCH_STATUS = 0
BEGIN
    IF OBJECT_ID(N'dbo.' + @Nome, N'U') IS NOT NULL
    BEGIN
        SET @Sql = N'SELECT @Numero = COUNT_BIG(*) FROM dbo.' + QUOTENAME(@Nome) + N';';
        EXEC sys.sp_executesql @Sql, N'@Numero bigint OUTPUT', @Numero OUTPUT;
        UPDATE @Conteggi SET Righe = @Numero WHERE Tabella = @Nome;
    END;
    FETCH NEXT FROM tabelle INTO @Nome;
END;
CLOSE tabelle;
DEALLOCATE tabelle;
SELECT Tabella, Righe, Attese,
       CASE WHEN Righe = Attese THEN N'OK' ELSE N'FERMARSI' END AS Stato
FROM @Conteggi ORDER BY Tabella;

IF COL_LENGTH(N'dbo.UtenteRegistrato', N'Attivo') = 1
    EXEC sys.sp_executesql N'SELECT COUNT_BIG(*) AS ClientiAttivi FROM dbo.UtenteRegistrato WHERE Attivo = 1;';
