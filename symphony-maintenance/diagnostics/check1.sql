select 'H1' t, count(*) from heading1 union all select 'H2',count(*) from heading2 union all select 'H3',count(*) from heading3 union all select 'H4',count(*) from heading4 union all select 'D1',count(*) from headdsp1 union all select 'D2',count(*) from headdsp2 union all select 'D3',count(*) from headdsp3 union all select 'D4',count(*) from headdsp4 union all select 'VED',count(*) from headingved union all select 'CAT',count(*) from catalog;
select browse_index, count(*) ved_rows, count(distinct heading_key) heads, count(distinct offset) cats from headingved group by browse_index order by 1;
select 'H1 no dsp' chk, count(*) from heading1 h where not exists (select 1 from headdsp1 d where d.headdsp_key=h.headdsp_key) union all
select 'H2 no dsp', count(*) from heading2 h where not exists (select 1 from headdsp2 d where d.headdsp_key=h.headdsp_key) union all
select 'H3 no dsp', count(*) from heading3 h where not exists (select 1 from headdsp3 d where d.headdsp_key=h.headdsp_key) union all
select 'H4 no dsp', count(*) from heading4 h where not exists (select 1 from headdsp4 d where d.headdsp_key=h.headdsp_key) union all
select 'D1 no head', count(*) from headdsp1 d where not exists (select 1 from heading1 h where d.headdsp_key=h.headdsp_key) union all
select 'D2 no head', count(*) from headdsp2 d where not exists (select 1 from heading2 h where d.headdsp_key=h.headdsp_key) union all
select 'D3 no head', count(*) from headdsp3 d where not exists (select 1 from heading3 h where d.headdsp_key=h.headdsp_key) union all
select 'D4 no head', count(*) from headdsp4 d where not exists (select 1 from heading4 h where d.headdsp_key=h.headdsp_key);
select 'VED1 no head' chk, count(*) from headingved v where browse_index=1 and not exists (select 1 from heading1 h where h.heading_key=v.heading_key) union all
select 'VED2 no head', count(*) from headingved v where browse_index=2 and not exists (select 1 from heading2 h where h.heading_key=v.heading_key) union all
select 'VED3 no head', count(*) from headingved v where browse_index=3 and not exists (select 1 from heading3 h where h.heading_key=v.heading_key) union all
select 'VED4 no head', count(*) from headingved v where browse_index=4 and not exists (select 1 from heading4 h where h.heading_key=v.heading_key) union all
select 'VED no catalog', count(*) from headingved v where not exists (select 1 from catalog c where c.catalog_key=v.offset);
select 'H1 cnt0' chk, count(*) from heading1 where number_of_catalogs<=0 union all
select 'H2 cnt0', count(*) from heading2 where number_of_catalogs<=0 union all
select 'H3 cnt0', count(*) from heading3 where number_of_catalogs<=0 union all
select 'H4 cnt0', count(*) from heading4 where number_of_catalogs<=0;
select 'CAT no title heading' chk, count(*) from catalog c where not exists (select 1 from headingved v where v.offset=c.catalog_key and v.browse_index=3);
select column_name from user_tab_columns where table_name='CATALOG' order by column_id
