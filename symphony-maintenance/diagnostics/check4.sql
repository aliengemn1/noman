select catalog_key, flexible_key, shadow, status, date_created, date_modified, sysdate_modified, create_name, modify_name, marc, marc_file, number_of_callnums from catalog where heading_offset=0 order by catalog_key;
select 'H1' t, count(*) from heading1 h, (select heading_key k, count(*) n from headingved where browse_index=1 group by heading_key) v where v.k=h.heading_key and v.n<>h.number_of_catalogs union all
select 'H2', count(*) from heading2 h, (select heading_key k, count(*) n from headingved where browse_index=2 group by heading_key) v where v.k=h.heading_key and v.n<>h.number_of_catalogs union all
select 'H3', count(*) from heading3 h, (select heading_key k, count(*) n from headingved where browse_index=3 group by heading_key) v where v.k=h.heading_key and v.n<>h.number_of_catalogs;
select max(heading_offset) maxoff, max(catalog_key) maxcat from catalog;
select * from (select catalog_key, heading_offset, date_created from catalog order by catalog_key desc) where rownum<=15
