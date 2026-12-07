-- Shorten well-known component_catalog IDs while preserving old diagram/API IDs.
-- Back up the database before applying. This migration intentionally aborts if
-- a destination ID already exists for the same version; merge that duplicate
-- catalog entry first instead of silently overwriting it.
BEGIN;

CREATE TEMP TABLE component_kind_abbrev (
    old_kind text PRIMARY KEY,
    new_kind text NOT NULL
) ON COMMIT DROP;

INSERT INTO component_kind_abbrev (old_kind, new_kind) VALUES
    ('normally-closed-contact', 'nc'),
    ('normally-open-contact', 'no'),
    ('induction-motor', 'im'),
    ('synchronous-motor', 'sm'),
    ('bidirectional-converter', 'bc'),
    ('resistive-load-bank', 'rlb'),
    ('resistive-inductive-load-bank', 'rilb'),
    ('ac-load-simulator', 'als'),
    ('dc-load-simulator', 'dls'),
    ('dc-combiner-box', 'dcb'),
    ('defect-simulator', 'ds'),
    ('energy-feedback-device', 'efd'),
    ('energy-storage-dc-dc-converter', 'esdc'),
    ('fault-cabinet', 'fc'),
    ('flexible-interconnection-device', 'fid'),
    ('lfp-battery', 'lfp'),
    ('line-simulator', 'ls'),
    ('busbar-switchgear', 'ms'),
    ('traction-load-simulator', 'tls'),
    ('neutral-grounding-simulator', 'ngs'),
    ('synchronous-generator-simulator', 'sgsd'),
    ('automation-test-terminal', 'att'),
    ('three-phase-voltage-regulator', 'tpv'),
    ('pv-dc-dc-converter', 'pvd'),
    ('pv-inverter', 'pvi'),
    ('pole-mounted-circuit-breaker', 'pmcb'),
    ('air-cooled-heat-pump', 'achp'),
    ('bidirectional-valve', 'bdv'),
    ('pressure-maintenance-unit', 'pmu'),
    ('check-valve', 'cv'),
    ('chilled-water-storage-tank', 'cwst'),
    ('hot-water-storage-tank', 'hwst'),
    ('micro-gas-turbine', 'mgtu'),
    ('fan-coil-unit', 'fcu'),
    ('flue-gas-heat-exchanger', 'fghx'),
    ('natural-gas-source', 'ngsrc'),
    ('hot-water-lithium-bromide-chiller', 'hwlbc'),
    ('gas-turbine', 'gt'),
    ('plate-heat-exchanger', 'phe'),
    ('two-winding-transformer', 't2w'),
    ('three-winding-transformer', 't3w'),
    ('image-template', 'img'),
    ('break-contact', 'nc'),
    ('make-contact', 'no'),
    ('async-motor', 'im'),
    ('sync-motor', 'sm'),
    ('converter-bidir', 'bc'),
    ('ac-resistive-simulated-load', 'rlb'),
    ('ac-rl-simulated-load', 'rilb'),
    ('ac-simulated-load', 'als'),
    ('dc-simulated-load', 'dls'),
    ('dc-combiner', 'dcb'),
    ('dsd', 'ds'),
    ('es-dcdc', 'esdc'),
    ('fcc', 'fc'),
    ('lls', 'ls'),
    ('msd', 'motor-simulator'),
    ('terminal', 'att'),
    ('pv-dcdc', 'pvd'),
    ('pvinv', 'pvi'),
    ('fcps', 'pmcb'),
    ('cpmu', 'pmu'),
    ('electrical-component', 'mgtu'),
    ('heat-exchanger', 'fghx'),
    ('hpc', 'ngsrc'),
    ('libr', 'hwlbc'),
    ('mgt', 'gt'),
    ('transformer-2w', 't2w'),
    ('transformer-3w', 't3w'),
    ('element-image-template', 'img');

DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM component_catalog source
        JOIN component_kind_abbrev mapping
          ON lower(source.kind) = lower(mapping.old_kind)
        GROUP BY source.version, mapping.new_kind
        HAVING count(*) > 1
    ) THEN
        RAISE EXCEPTION 'Multiple source component IDs map to one abbreviation in the same version; resolve duplicate catalog rows before retrying';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM component_catalog source
        JOIN component_kind_abbrev mapping
          ON lower(source.kind) = lower(mapping.old_kind)
        JOIN component_catalog target
          ON target.version = source.version
         AND lower(target.kind) = lower(mapping.new_kind)
         AND target.id <> source.id
        WHERE NOT EXISTS (
            SELECT 1
            FROM component_kind_abbrev moving_target
            WHERE lower(moving_target.old_kind) = lower(target.kind)
              AND lower(moving_target.new_kind) <> lower(moving_target.old_kind)
        )
    ) THEN
        RAISE EXCEPTION 'Component ID abbreviation collision; merge duplicate component_catalog rows before retrying';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM component_catalog
        WHERE left(kind, length('__kind_abbrev_tmp__')) = '__kind_abbrev_tmp__'
    ) THEN
        RAISE EXCEPTION 'Temporary component ID prefix already exists in component_catalog';
    END IF;
END $$;

CREATE FUNCTION pg_temp.remap_component_refs(document jsonb, mapping jsonb)
RETURNS jsonb
LANGUAGE plpgsql
IMMUTABLE
AS $$
DECLARE
    result jsonb;
    item record;
    mapped text;
BEGIN
    IF document IS NULL THEN
        RETURN NULL;
    END IF;

    CASE jsonb_typeof(document)
        WHEN 'object' THEN
            result := '{}'::jsonb;
            FOR item IN SELECT key, value FROM jsonb_each(document)
            LOOP
                IF item.key IN ('kind', 'image_catalog_id')
                   AND jsonb_typeof(item.value) = 'string' THEN
                    mapped := mapping ->> (item.value #>> '{}');
                    IF mapped IS NOT NULL THEN
                        result := result || jsonb_build_object(item.key, mapped);
                    ELSE
                        result := result || jsonb_build_object(
                            item.key,
                            pg_temp.remap_component_refs(item.value, mapping)
                        );
                    END IF;
                ELSE
                    result := result || jsonb_build_object(
                        item.key,
                        pg_temp.remap_component_refs(item.value, mapping)
                    );
                END IF;
            END LOOP;
            RETURN result;
        WHEN 'array' THEN
            SELECT COALESCE(
                jsonb_agg(pg_temp.remap_component_refs(value, mapping) ORDER BY ordinal),
                '[]'::jsonb
            )
            INTO result
            FROM jsonb_array_elements(document) WITH ORDINALITY AS arr(value, ordinal);
            RETURN result;
        ELSE
            RETURN document;
    END CASE;
END;
$$;

CREATE TEMP TABLE component_kind_mapping_json ON COMMIT DROP AS
SELECT jsonb_object_agg(old_kind, new_kind) AS value
FROM component_kind_abbrev;

-- Move keys out of the way first because old short IDs may also be new targets.
UPDATE component_catalog catalog
SET kind = '__kind_abbrev_tmp__' || mapping.new_kind,
    catalog_json = CASE
        WHEN catalog.catalog_json IS NULL THEN NULL
        ELSE jsonb_set(catalog.catalog_json::jsonb, '{id}', to_jsonb(mapping.new_kind), true)::text
    END
FROM component_kind_abbrev mapping
WHERE catalog.kind = mapping.old_kind
  AND catalog.kind <> mapping.new_kind;

UPDATE component_catalog
SET kind = substr(kind, length('__kind_abbrev_tmp__') + 1)
WHERE left(kind, length('__kind_abbrev_tmp__')) = '__kind_abbrev_tmp__';

-- Keep catalog_json.id consistent even for rows already stored under an alias.
UPDATE component_catalog
SET catalog_json = jsonb_set(catalog_json::jsonb, '{id}', to_jsonb(kind), true)::text
WHERE catalog_json IS NOT NULL;

UPDATE topology_element_icon icon
SET element_kind = mapping.new_kind
FROM component_kind_abbrev mapping
WHERE icon.element_kind = mapping.old_kind;

UPDATE topology_documents
SET diagram_json = pg_temp.remap_component_refs(
    diagram_json::jsonb,
    (SELECT value FROM component_kind_mapping_json)
)::text
WHERE diagram_json IS NOT NULL;

UPDATE topology_documents_his
SET diagram_json = pg_temp.remap_component_refs(
    diagram_json::jsonb,
    (SELECT value FROM component_kind_mapping_json)
)::text
WHERE diagram_json IS NOT NULL;

UPDATE packaged_topologies
SET entry_json = pg_temp.remap_component_refs(
    entry_json::jsonb,
    (SELECT value FROM component_kind_mapping_json)
)::text
WHERE entry_json IS NOT NULL;

COMMIT;
