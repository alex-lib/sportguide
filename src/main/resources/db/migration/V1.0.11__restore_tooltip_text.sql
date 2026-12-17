-- The original @Lob mapping stored a large object OID in the text column.
-- Leave inline text, later revisions and the original objects intact.
UPDATE app_schema.tooltips AS tip
SET content = convert_from(lo_get(obj.oid), 'UTF8')
FROM pg_catalog.pg_largeobject_metadata AS obj
WHERE tip.revision = 1
  AND tip.content = obj.oid::text;
