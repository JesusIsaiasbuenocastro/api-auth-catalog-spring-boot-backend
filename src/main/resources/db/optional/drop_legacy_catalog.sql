-- OPCIONAL y DESTRUCTIVO. NO lo ejecuta Flyway (está fuera de db/migration).
-- Elimina el catálogo relacional anterior, reemplazado por tenant_site_config (JSON por cliente).
-- Haz un respaldo antes. Si necesitas conservar esos productos, conviértelos primero al JSON "items" de cada cliente.
DROP TABLE IF EXISTS catalog_item_images;
DROP TABLE IF EXISTS catalog_items;
