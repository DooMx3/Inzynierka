-- =====================================================================
-- Typy wyliczeniowe (ENUM)
-- =====================================================================
CREATE TYPE membership_status AS ENUM ('NONE', 'PENDING', 'MEMBER');
CREATE TYPE user_role_type    AS ENUM ('OWNER', 'WORKER', 'OENOLOGIST');
CREATE TYPE batch_stage       AS ENUM ('MUST', 'FERMENTING', 'AGED', 'BLENDED');
CREATE TYPE task_type         AS ENUM ('GENERAL', 'SPRAYING', 'HARVEST', 'FIELD_WORK', 'EQUIPMENT_MAINTENANCE');

-- =====================================================================
-- Organizacja i użytkownicy
-- =====================================================================
CREATE TABLE organisation (
	id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	name        VARCHAR(255) NOT NULL,
	tax_id      VARCHAR(20),
	street      VARCHAR(255),
	postal_code VARCHAR(20),
	city        VARCHAR(255) NOT NULL,
	logo_path   VARCHAR(255),
	motto       VARCHAR(512),
	active      BOOLEAN NOT NULL DEFAULT true,
	created_at  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE app_user (
	id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	organisation_id   UUID REFERENCES organisation(id) ON DELETE SET NULL,
	membership_status membership_status NOT NULL DEFAULT 'NONE',
	first_name        VARCHAR(128) NOT NULL,
	last_name         VARCHAR(128) NOT NULL,
	phone_number      VARCHAR(16),
	password_hash     VARCHAR(255) NOT NULL,
	email             VARCHAR(255) NOT NULL UNIQUE,
	active            BOOLEAN NOT NULL DEFAULT true
);

COMMENT ON COLUMN app_user.membership_status IS
	'NONE = brak organizacji, PENDING = zaproszenie czeka na odpowiedz, MEMBER = zaakceptowane czlonkostwo.';
COMMENT ON COLUMN app_user.first_name IS 'Imie uzytkownika';
COMMENT ON COLUMN app_user.last_name  IS 'Nazwisko uzytkownika';

CREATE TABLE user_role (
	id      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
	role    user_role_type NOT NULL,
	UNIQUE (user_id, role)
);

CREATE TABLE refresh_token (
	id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	token      VARCHAR(255) NOT NULL UNIQUE,
	user_id    UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
	created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
	expires_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE password_reset_token (
	id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	token_hash  VARCHAR(255) NOT NULL UNIQUE,
	user_id     UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
	expiry_date TIMESTAMPTZ NOT NULL,
	used        BOOLEAN NOT NULL DEFAULT false
);

-- =====================================================================
-- Słowniki i składniki
-- =====================================================================
CREATE TABLE equipment_type (
	id   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	name VARCHAR(255) NOT NULL
);

CREATE TABLE record_type (
	id   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	type VARCHAR(255) NOT NULL
);

CREATE TABLE ingredient (
	id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	name                  VARCHAR(255) NOT NULL,
	energy_content        NUMERIC(8,2) NOT NULL,  -- kcal / 100 g
	fat                   NUMERIC(8,2) NOT NULL,
	saturated_fatty_acids NUMERIC(8,2) NOT NULL,
	carbs                 NUMERIC(8,2) NOT NULL,
	sugars                NUMERIC(8,2) NOT NULL,
	protein               NUMERIC(8,2) NOT NULL,
	salt                  NUMERIC(8,2) NOT NULL,
	fibers                NUMERIC(8,2) NOT NULL
);

-- =====================================================================
-- Winnica: pola, sprzęt, opryski, choroby
-- =====================================================================
CREATE TABLE field (
	id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	grape_type      VARCHAR(255) NOT NULL,
	organisation_id UUID NOT NULL REFERENCES organisation(id) ON DELETE CASCADE,
	active          BOOLEAN NOT NULL DEFAULT true,
	area            INTEGER
);

CREATE TABLE equipment (
	id                          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	organisation_id             UUID NOT NULL REFERENCES organisation(id) ON DELETE CASCADE,
	name                        VARCHAR(255) NOT NULL,
	type_id                     UUID NOT NULL REFERENCES equipment_type(id),
	end_of_technical_inspection DATE,
	active                      BOOLEAN NOT NULL DEFAULT true
);

CREATE TABLE substance (
	id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	name            VARCHAR(255) NOT NULL,
	organisation_id UUID NOT NULL REFERENCES organisation(id) ON DELETE CASCADE,
	active          BOOLEAN NOT NULL DEFAULT true
);

CREATE TABLE spraying (
	id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	field_id        UUID NOT NULL REFERENCES field(id) ON DELETE CASCADE,
	organisation_id UUID NOT NULL REFERENCES organisation(id) ON DELETE CASCADE,
	equipment_id    UUID NOT NULL REFERENCES equipment(id),
	spraying_date   DATE,
	substance_id    UUID NOT NULL REFERENCES substance(id),
	quantity        INTEGER NOT NULL,
	due             DATE
);

CREATE TABLE disease (
	id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	name          VARCHAR(255) NOT NULL,
	date_observed DATE NOT NULL,
	field_id      UUID NOT NULL REFERENCES field(id) ON DELETE CASCADE
);

-- =====================================================================
-- Zbiory
-- =====================================================================
CREATE TABLE harvest (
	id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	organisation_id UUID NOT NULL REFERENCES organisation(id) ON DELETE CASCADE,
	date            DATE NOT NULL,
	amount          INTEGER NOT NULL  -- kg winogron
);

CREATE TABLE field_harvest (
	id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	field_id   UUID NOT NULL REFERENCES field(id) ON DELETE CASCADE,
	harvest_id UUID NOT NULL REFERENCES harvest(id) ON DELETE CASCADE,
	UNIQUE (field_id, harvest_id)
);

-- =====================================================================
-- Partie (moszcz -> fermentacja -> dojrzewanie -> blend)
-- =====================================================================
CREATE TABLE batch (
	id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	organisation_id UUID NOT NULL REFERENCES organisation(id) ON DELETE CASCADE,
	name            VARCHAR(255),
	stage           batch_stage NOT NULL,
	quantity        NUMERIC(10,2) NOT NULL,  -- litry
	is_spoiled      BOOLEAN NOT NULL DEFAULT false,
	deleted         BOOLEAN NOT NULL DEFAULT false,
	created_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Skąd się wzięła partia: z partii A przelano X litrów do partii B
CREATE TABLE batch_source (
	id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	source_batch_id UUID NOT NULL REFERENCES batch(id) ON DELETE CASCADE,
	target_batch_id UUID NOT NULL REFERENCES batch(id) ON DELETE CASCADE,
	organisation_id UUID NOT NULL REFERENCES organisation(id) ON DELETE CASCADE,
	quantity        NUMERIC(10,2) NOT NULL,
	CHECK (source_batch_id <> target_batch_id),
	UNIQUE (source_batch_id, target_batch_id)
);

-- Zbiór -> partia moszczu
CREATE TABLE harvest_batch (
	id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	harvest_id      UUID NOT NULL REFERENCES harvest(id) ON DELETE CASCADE,
	batch_id        UUID NOT NULL REFERENCES batch(id) ON DELETE CASCADE,
	quantity        NUMERIC(10,2) NOT NULL,  -- litry moszczu
	organisation_id UUID NOT NULL REFERENCES organisation(id) ON DELETE CASCADE,
	UNIQUE (harvest_id, batch_id)
);

-- Składniki dodane do partii
CREATE TABLE batch_ingredient (
	id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	batch_id        UUID NOT NULL REFERENCES batch(id) ON DELETE CASCADE,
	ingredient_id   UUID NOT NULL REFERENCES ingredient(id),
	quantity        NUMERIC(10,2) NOT NULL,
	organisation_id UUID NOT NULL REFERENCES organisation(id) ON DELETE CASCADE
);

-- =====================================================================
-- Butelkowanie i oferta
-- =====================================================================
CREATE TABLE bottling (
	id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	organisation_id UUID NOT NULL REFERENCES organisation(id) ON DELETE CASCADE,
	batch_id        UUID NOT NULL REFERENCES batch(id),
	name            VARCHAR(255) NOT NULL,
	description     TEXT,
	quantity        NUMERIC(10,2) NOT NULL,  -- litry
	bottled_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
	active          BOOLEAN NOT NULL DEFAULT true
);

CREATE TABLE offering (
	id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	organisation_id UUID NOT NULL REFERENCES organisation(id) ON DELETE CASCADE,
	wine_id         UUID NOT NULL REFERENCES bottling(id) ON DELETE CASCADE,
	price           NUMERIC(10,2) NOT NULL
);

-- =====================================================================
-- Pomiary i zadania
-- =====================================================================
CREATE TABLE record (
	id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	organisation_id UUID NOT NULL REFERENCES organisation(id) ON DELETE CASCADE,
	record_type_id  UUID NOT NULL REFERENCES record_type(id),
	batch_id        UUID REFERENCES batch(id) ON DELETE CASCADE,
	sugar_level     NUMERIC(6,2),  -- g/l
	acidity         NUMERIC(5,2),  -- g/l
	ph              NUMERIC(4,2),
	temperature     NUMERIC(5,2),  -- deg C
	alcohol_content NUMERIC(4,2),  -- % obj
	active          BOOLEAN NOT NULL DEFAULT true
);

CREATE TABLE task (
	id                       UUID PRIMARY KEY DEFAULT gen_random_uuid(),
	organisation_id          UUID NOT NULL REFERENCES organisation(id) ON DELETE CASCADE,
	created_by_id            UUID NOT NULL REFERENCES app_user(id),
	creator_role_at_creation user_role_type NOT NULL,
	assigned_to_id           UUID NOT NULL REFERENCES app_user(id),
	task_type                task_type NOT NULL,
	name                     VARCHAR(255) NOT NULL,
	description              VARCHAR(2000),
	field_id                 UUID REFERENCES field(id) ON DELETE SET NULL,
	equipment_id             UUID REFERENCES equipment(id) ON DELETE SET NULL,
	substance_id             UUID REFERENCES substance(id) ON DELETE SET NULL,
	batch_id                 UUID REFERENCES batch(id) ON DELETE SET NULL,
	bottling_id              UUID REFERENCES bottling(id) ON DELETE SET NULL,
	record_id                UUID REFERENCES record(id) ON DELETE SET NULL,
	started_at               DATE,
	completed_at             DATE,
	due_date                 DATE,
	active                   BOOLEAN NOT NULL DEFAULT true,
	CHECK (
		(task_type = 'GENERAL')
		OR (task_type = 'SPRAYING'
			AND field_id IS NOT NULL AND substance_id IS NOT NULL
			AND batch_id IS NULL AND bottling_id IS NULL AND record_id IS NULL)
		OR (task_type IN ('HARVEST', 'FIELD_WORK')
			AND field_id IS NOT NULL AND substance_id IS NULL
			AND batch_id IS NULL AND bottling_id IS NULL AND record_id IS NULL)
		OR (task_type = 'EQUIPMENT_MAINTENANCE'
			AND field_id IS NULL AND equipment_id IS NOT NULL AND substance_id IS NULL
			AND batch_id IS NULL AND bottling_id IS NULL AND record_id IS NULL)
	)
);

-- =====================================================================
-- Indeksy
-- =====================================================================
CREATE INDEX idx_app_user_organisation_id ON app_user(organisation_id);
CREATE INDEX idx_refresh_token_user_id ON refresh_token(user_id);
CREATE INDEX idx_password_reset_token_user_id ON password_reset_token(user_id);

CREATE INDEX idx_field_organisation_id ON field(organisation_id);
CREATE INDEX idx_equipment_organisation_id ON equipment(organisation_id);
CREATE INDEX idx_equipment_type_id ON equipment(type_id);
CREATE INDEX idx_substance_organisation_id ON substance(organisation_id);
CREATE INDEX idx_spraying_organisation_id ON spraying(organisation_id);
CREATE INDEX idx_spraying_field_id ON spraying(field_id);
CREATE INDEX idx_spraying_equipment_id ON spraying(equipment_id);
CREATE INDEX idx_spraying_substance_id ON spraying(substance_id);
CREATE INDEX idx_disease_field_id ON disease(field_id);

CREATE INDEX idx_harvest_organisation_id ON harvest(organisation_id);
CREATE INDEX idx_field_harvest_harvest_id ON field_harvest(harvest_id);

CREATE INDEX idx_batch_organisation_stage ON batch(organisation_id, stage) WHERE NOT deleted;
CREATE INDEX idx_batch_source_target_batch_id ON batch_source(target_batch_id);
CREATE INDEX idx_batch_source_organisation_id ON batch_source(organisation_id);
CREATE INDEX idx_harvest_batch_batch_id ON harvest_batch(batch_id);
CREATE INDEX idx_batch_ingredient_batch_id ON batch_ingredient(batch_id);
CREATE INDEX idx_batch_ingredient_ingredient_id ON batch_ingredient(ingredient_id);
CREATE INDEX idx_batch_ingredient_organisation_id ON batch_ingredient(organisation_id);

CREATE INDEX idx_bottling_organisation_id ON bottling(organisation_id);
CREATE INDEX idx_bottling_batch_id ON bottling(batch_id);
CREATE INDEX idx_offering_organisation_id ON offering(organisation_id);
CREATE INDEX idx_offering_wine_id ON offering(wine_id);

CREATE INDEX idx_record_organisation_id ON record(organisation_id);
CREATE INDEX idx_record_record_type_id ON record(record_type_id);
CREATE INDEX idx_record_batch_id ON record(batch_id);

CREATE INDEX idx_task_organisation_due_date ON task(organisation_id, due_date);
CREATE INDEX idx_task_assigned_to_id ON task(assigned_to_id);
CREATE INDEX idx_task_created_by_id ON task(created_by_id);
CREATE INDEX idx_task_batch_id ON task(batch_id);
CREATE INDEX idx_task_bottling_id ON task(bottling_id);
CREATE INDEX idx_task_record_id ON task(record_id);
