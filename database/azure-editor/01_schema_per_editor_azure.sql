SET ANSI_NULLS ON;
SET ANSI_PADDING ON;
SET ANSI_WARNINGS ON;
SET ARITHABORT ON;
SET CONCAT_NULL_YIELDS_NULL ON;
SET QUOTED_IDENTIFIER ON;
SET NUMERIC_ROUNDABORT OFF;
SET XACT_ABORT ON;

-- Copia per editor query Azure: eseguire solo su AtelierDAuriaDev vuoto.
IF DB_NAME() <> N'AtelierDAuriaDev'
    THROW 51090, N'Database errato: aprire AtelierDAuriaDev prima di procedere.', 1;
IF EXISTS (SELECT 1 FROM sys.tables WHERE schema_id = SCHEMA_ID(N'dbo'))
    THROW 51091, N'Schema gia presente: interrompere per evitare doppie installazioni.', 1;

BEGIN TRY
    BEGIN TRANSACTION;


CREATE TABLE dbo.UtenteRegistrato (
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
    CONSTRAINT CK_UtenteRegistrato_PasswordHash CHECK (PasswordHash LIKE N'$argon2id$%')
);

CREATE TABLE dbo.Amministratore (
    CF NVARCHAR(16) NOT NULL,
    Email NVARCHAR(255) COLLATE Latin1_General_100_CI_AS_SC NOT NULL,
    Nome NVARCHAR(100) NOT NULL,
    Cognome NVARCHAR(100) NOT NULL,
    PasswordHash NVARCHAR(255) NOT NULL,
    Ruolo NVARCHAR(20) COLLATE Latin1_General_100_BIN2 NOT NULL
        CONSTRAINT DF_Amministratore_Ruolo DEFAULT (N'AMMINISTRATORE'),
    CONSTRAINT PK_Amministratore PRIMARY KEY (CF),
    CONSTRAINT UQ_Amministratore_Email UNIQUE (Email),
    CONSTRAINT CK_Amministratore_Email CHECK (
        LEN(Email) > 0 AND DATALENGTH(Email) = DATALENGTH(TRIM(Email))
    ),
    CONSTRAINT CK_Amministratore_PasswordHash CHECK (PasswordHash LIKE N'$argon2id$%'),
    CONSTRAINT CK_Amministratore_Ruolo CHECK (
        Ruolo = N'AMMINISTRATORE' AND DATALENGTH(Ruolo) = DATALENGTH(N'AMMINISTRATORE')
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
        Tipo IN (N'ABITO', N'ACCESSORIO') AND DATALENGTH(Tipo) = DATALENGTH(TRIM(Tipo))
    ),
    CONSTRAINT CK_Prodotto_Nome CHECK (LEN(TRIM(Nome)) > 0),
    CONSTRAINT CK_Prodotto_Prezzo CHECK (Prezzo >= 0)
);

CREATE TABLE dbo.Abito (
    IdProdotto VARCHAR(255) COLLATE Latin1_General_100_BIN2_UTF8 NOT NULL,
    Tipo NVARCHAR(12) COLLATE Latin1_General_100_BIN2 NOT NULL CONSTRAINT DF_Abito_Tipo DEFAULT (N'ABITO'),
    Designer VARCHAR(255) COLLATE Latin1_General_100_CI_AS_SC_UTF8 NOT NULL,
    Stile VARCHAR(100) COLLATE Latin1_General_100_CI_AS_SC_UTF8 NOT NULL,
    CONSTRAINT PK_Abito PRIMARY KEY (IdProdotto),
    CONSTRAINT FK_Abito_Prodotto FOREIGN KEY (IdProdotto) REFERENCES dbo.Prodotto (IdProdotto),
    CONSTRAINT FK_Abito_ProdottoTipo FOREIGN KEY (IdProdotto, Tipo) REFERENCES dbo.Prodotto (IdProdotto, Tipo),
    CONSTRAINT CK_Abito_Tipo CHECK (Tipo = N'ABITO' AND DATALENGTH(Tipo) = DATALENGTH(N'ABITO')),
    CONSTRAINT CK_Abito_Descrittivi CHECK (LEN(TRIM(Designer)) > 0 AND LEN(TRIM(Stile)) > 0)
);

CREATE TABLE dbo.Accessorio (
    IdProdotto VARCHAR(255) COLLATE Latin1_General_100_BIN2_UTF8 NOT NULL,
    TipoProdotto NVARCHAR(12) COLLATE Latin1_General_100_BIN2 NOT NULL
        CONSTRAINT DF_Accessorio_TipoProdotto DEFAULT (N'ACCESSORIO'),
    Tipo VARCHAR(255) COLLATE Latin1_General_100_CI_AS_SC_UTF8 NOT NULL,
    CONSTRAINT PK_Accessorio PRIMARY KEY (IdProdotto),
    CONSTRAINT FK_Accessorio_Prodotto FOREIGN KEY (IdProdotto) REFERENCES dbo.Prodotto (IdProdotto),
    CONSTRAINT FK_Accessorio_ProdottoTipo FOREIGN KEY (IdProdotto, TipoProdotto) REFERENCES dbo.Prodotto (IdProdotto, Tipo),
    CONSTRAINT CK_Accessorio_TipoProdotto CHECK (
        TipoProdotto = N'ACCESSORIO' AND DATALENGTH(TipoProdotto) = DATALENGTH(N'ACCESSORIO')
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
        Taglia IN (N'XS', N'S', N'M', N'L', N'XL', N'XXL', N'UNICA')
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
    Stato NVARCHAR(32) COLLATE Latin1_General_100_BIN2 NOT NULL CONSTRAINT DF_Ordine_Stato DEFAULT (N'CREATO'),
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
        Stato IN (N'CREATO', N'IN_ATTESA_DI_CONFERMA', N'CONFERMATO', N'IN_SPEDIZIONE', N'CHIUSO')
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
        CONSTRAINT DF_Appuntamento_Stato DEFAULT (N'CONFERMATO'),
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
        Stato IN (N'CONFERMATO', N'ANNULLATO') AND DATALENGTH(Stato) = DATALENGTH(TRIM(Stato))
    )
);

CREATE UNIQUE INDEX UX_Appuntamento_SedeDataOraAttiva
    ON dbo.Appuntamento (Sede, DataOra)
    WHERE Stato = N'CONFERMATO';

CREATE INDEX IX_Appuntamento_ClienteData ON dbo.Appuntamento (IdCliente, DataOra);
CREATE INDEX IX_Appuntamento_Amministratore ON dbo.Appuntamento (CFAmministratore);
CREATE INDEX IX_Ordine_ClienteData ON dbo.Ordine (IdCliente, DataOrdine);
CREATE INDEX IX_RigaCarrello_Variante ON dbo.RigaCarrello (IdVariante);
CREATE INDEX IX_RigaOrdine_Variante ON dbo.RigaOrdine (IdVariante);

    EXEC sys.sp_executesql N'CREATE VIEW dbo.GiacenzaProdotto
AS
SELECT p.IdProdotto,
       COALESCE(SUM(CONVERT(BIGINT, v.[QuantitàDisp])), CONVERT(BIGINT, 0)) AS QuantitaTotale
FROM dbo.Prodotto AS p
LEFT JOIN dbo.VarianteProdotto AS v ON v.IdProdotto = p.IdProdotto AND v.Attiva = 1
GROUP BY p.IdProdotto;';

    EXEC sys.sp_executesql N'CREATE TRIGGER dbo.TR_UtenteRegistrato_EmailCondivisa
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
        THROW 51001, N''Email già associata a un amministratore.'', 1;
END;';

    EXEC sys.sp_executesql N'CREATE TRIGGER dbo.TR_Amministratore_EmailCondivisa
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
        THROW 51001, N''Email già associata a un cliente.'', 1;
END;';

    COMMIT TRANSACTION;
END TRY
BEGIN CATCH
    IF XACT_STATE() <> 0
        ROLLBACK TRANSACTION;
    THROW;
END CATCH;

SELECT DB_NAME() AS DatabaseCorrente,
       (SELECT COUNT(*) FROM sys.tables WHERE schema_id = SCHEMA_ID(N'dbo')) AS TabelleCreate,
       (SELECT COUNT(*) FROM sys.foreign_keys WHERE schema_id = SCHEMA_ID(N'dbo')) AS ChiaviEsterneCreate;
