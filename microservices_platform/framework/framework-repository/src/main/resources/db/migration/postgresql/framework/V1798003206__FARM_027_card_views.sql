-- FARM-027: Airbnb-style CARD views (expand-only).
-- A view may now render as a card collection: view-level layout options plus a
-- per-field card slot saying where the field sits on the card. Grid rendering
-- is untouched; fields without a slot simply don't appear on cards.

ALTER TABLE fk_views
    ADD COLUMN card_columns       INT         NOT NULL DEFAULT 3,
    ADD COLUMN image_aspect_ratio VARCHAR(10) NOT NULL DEFAULT '4:3';

ALTER TABLE fk_view_fields
    ADD COLUMN card_slot VARCHAR(20);

-- ── Product browsing becomes the Airbnb-like card experience ────────────────
UPDATE fk_views v
   SET view_type = 'CARD'
  FROM fk_models m
 WHERE v.model_id = m.id
   AND m.model_name = 'product'
   AND v.view_name = 'product_list';

-- Slot assignments for the existing product columns
UPDATE fk_view_fields f
   SET card_slot = c.slot
  FROM (VALUES ('title', 'TITLE'),
               ('price', 'PRICE'),
               ('stockQuantity', 'META')) AS c(field_name, slot),
       fk_views v
  JOIN fk_models m ON v.model_id = m.id
 WHERE f.view_id = v.id
   AND m.model_name = 'product'
   AND v.view_name = 'product_list'
   AND f.field_name = c.field_name;

-- New card-only fields: cover photo, unit subtitle, organic badge
INSERT INTO fk_view_fields (view_id, field_name, display_label, data_type, visible, searchable, sort_order, card_slot)
SELECT v.id, c.field_name, c.display_label, c.data_type, TRUE, FALSE, c.sort_order, c.slot
  FROM fk_views v
  JOIN fk_models m ON v.model_id = m.id,
       (VALUES ('images',  'Photos',  'IMAGE',  0, 'IMAGE'),
               ('unit',    'Unit',    'STRING', 4, 'SUBTITLE'),
               ('organic', 'Organic', 'BOOLEAN', 5, 'BADGE')) AS c(field_name, display_label, data_type, sort_order, slot)
 WHERE m.model_name = 'product'
   AND v.view_name = 'product_list'
   AND NOT EXISTS (SELECT 1 FROM fk_view_fields f
                    WHERE f.view_id = v.id AND f.field_name = c.field_name);

-- ── Yard request views (FARM-028: farmer → yard delivery requests) ─────────
INSERT INTO fk_models (model_name, display_name, description) VALUES
    ('yard_request', 'Yard Request', 'Farmer-to-yard produce delivery request (accepted before the farmer brings material)');

INSERT INTO fk_views (model_id, view_name, view_type)
SELECT id, 'yard_request_list', 'GRID' FROM fk_models WHERE model_name = 'yard_request';

INSERT INTO fk_view_fields (view_id, field_name, display_label, data_type, visible, searchable, sort_order)
SELECT v.id, c.field_name, c.display_label, c.data_type, TRUE, c.searchable, c.sort_order
  FROM fk_views v
  JOIN fk_models m ON v.model_id = m.id,
       (VALUES ('materialName',  'Material',       'STRING',   TRUE,  1),
               ('quantity',      'Quantity',       'DECIMAL',  FALSE, 2),
               ('unit',          'Unit',           'STRING',   FALSE, 3),
               ('expectedPrice', 'Expected Price', 'DECIMAL',  FALSE, 4),
               ('yardName',      'Yard',           'STRING',   TRUE,  5),
               ('status',        'Status',         'STRING',   FALSE, 6),
               ('requestedAt',   'Requested',      'DATETIME', FALSE, 7)
       ) AS c(field_name, display_label, data_type, searchable, sort_order)
 WHERE m.model_name = 'yard_request'
   AND v.view_name = 'yard_request_list';
