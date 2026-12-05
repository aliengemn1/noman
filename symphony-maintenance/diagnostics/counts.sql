select to_char(sysdate,'YYYY-MM-DD HH24:MI:SS') snap_time from dual;
select 'CATALOG' tbl, count(*) n from catalog union all
select 'MARC0', count(*) from marc0 union all
select 'CALLNUM', count(*) from callnum union all
select 'ITEM', count(*) from item union all
select 'AUTHORITY', count(*) from authority union all
select 'AUTHINDEX', count(*) from authindex union all
select 'AUTHORVED', count(*) from authorved union all
select 'HEADINGVED', count(*) from headingved union all
select 'HEADING1', count(*) from heading1 union all
select 'HEADING2', count(*) from heading2 union all
select 'HEADING3', count(*) from heading3 union all
select 'HEADING4', count(*) from heading4 union all
select 'HEADING5', count(*) from heading5 union all
select 'HEADING6', count(*) from heading6 union all
select 'HEADING7', count(*) from heading7 union all
select 'HEADDSP1', count(*) from headdsp1 union all
select 'HEADDSP2', count(*) from headdsp2 union all
select 'HEADDSP3', count(*) from headdsp3 union all
select 'HEADDSP4', count(*) from headdsp4 union all
select 'HEADDSP5', count(*) from headdsp5 union all
select 'HEADDSP6', count(*) from headdsp6 union all
select 'HEADDSP7', count(*) from headdsp7 union all
select 'HEADLINK1', count(*) from headlink1 union all
select 'HEADLINK2', count(*) from headlink2 union all
select 'HEADLINK3', count(*) from headlink3 union all
select 'HEADLINK4', count(*) from headlink4 union all
select 'HEADNORM1', count(*) from headnorm1 union all
select 'HEADNORM2', count(*) from headnorm2 union all
select 'HEADNORM3', count(*) from headnorm3 union all
select 'HEADNORM4', count(*) from headnorm4 union all
select 'USERS', count(*) from users union all
select 'CHARGE', count(*) from charge;
select browse_index, count(*) ved_rows from headingved group by browse_index order by 1;
select 'CAT unindexed (offset=0)' chk, count(*) from catalog where heading_offset=0
