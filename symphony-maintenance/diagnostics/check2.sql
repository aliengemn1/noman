select count(*) cats, count(heading_offset) with_off, sum(case when heading_offset=0 then 1 else 0 end) off0, count(distinct heading_offset) dist_off from catalog;
select 'VED no catalog' chk, count(*) from headingved v where not exists (select 1 from catalog c where c.heading_offset=v.offset);
select browse_index, count(*) from (select browse_index, offset from headingved v where not exists (select 1 from catalog c where c.heading_offset=v.offset) group by browse_index, offset) group by browse_index;
select 'CAT no VED' chk, count(*) from catalog c where c.heading_offset>0 and not exists (select 1 from headingved v where v.offset=c.heading_offset);
select 'CAT no title' chk, count(*) from catalog c where c.shadow=0 and not exists (select 1 from headingved v where v.offset=c.heading_offset and v.browse_index=3);
select 'H1 cnt mismatch' chk, count(*) from heading1 h, (select heading_key k, count(distinct offset) n from headingved where browse_index=1 group by heading_key) v where v.k=h.heading_key and v.n<>h.number_of_catalogs union all
select 'H2 cnt mismatch', count(*) from heading2 h, (select heading_key k, count(distinct offset) n from headingved where browse_index=2 group by heading_key) v where v.k=h.heading_key and v.n<>h.number_of_catalogs union all
select 'H3 cnt mismatch', count(*) from heading3 h, (select heading_key k, count(distinct offset) n from headingved where browse_index=3 group by heading_key) v where v.k=h.heading_key and v.n<>h.number_of_catalogs union all
select 'H4 cnt mismatch', count(*) from heading4 h, (select heading_key k, count(distinct offset) n from headingved where browse_index=4 group by heading_key) v where v.k=h.heading_key and v.n<>h.number_of_catalogs;
select 'H1 no VED' chk, count(*) from heading1 h where not exists (select 1 from headingved v where v.browse_index=1 and v.heading_key=h.heading_key) union all
select 'H2 no VED', count(*) from heading2 h where not exists (select 1 from headingved v where v.browse_index=2 and v.heading_key=h.heading_key) union all
select 'H3 no VED', count(*) from heading3 h where not exists (select 1 from headingved v where v.browse_index=3 and v.heading_key=h.heading_key) union all
select 'H4 no VED', count(*) from heading4 h where not exists (select 1 from headingved v where v.browse_index=4 and v.heading_key=h.heading_key);
select 'H3 dup term' chk, count(*) from (select term, library from heading3 group by term, library having count(*)>1) union all
select 'H1 dup term', count(*) from (select term, library from heading1 group by term, library having count(*)>1) union all
select 'H2 dup term', count(*) from (select term, library from heading2 group by term, library having count(*)>1);
select d.headdsp_key, d.display_term from headdsp1 d where not exists (select 1 from heading1 h where d.headdsp_key=h.headdsp_key);
select d.headdsp_key, d.display_term from headdsp3 d where not exists (select 1 from heading3 h where d.headdsp_key=h.headdsp_key);
select * from (select h.heading_key, h.term, h.number_of_catalogs, d.display_term from heading3 h, headdsp3 d where d.headdsp_key=h.headdsp_key order by h.heading_key desc) where rownum<=8;
select 'D3 replacement char' chk, count(*) from headdsp3 where instr(display_term, unistr('\FFFD'))>0 or display_term like '%?%?%' union all
select 'D1 replacement char', count(*) from headdsp1 where instr(display_term, unistr('\FFFD'))>0 or display_term like '%?%?%' union all
select 'D2 replacement char', count(*) from headdsp2 where instr(display_term, unistr('\FFFD'))>0 or display_term like '%?%?%'
