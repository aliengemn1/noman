import java.sql.*;import java.nio.file.*;
public class Q{public static void main(String[] a)throws Exception{
 Class.forName("oracle.jdbc.OracleDriver");
 Connection c=DriverManager.getConnection(a[0],a[1],a[2]);
 String sql=a.length>3?(a[3].startsWith("@")?new String(Files.readAllBytes(Paths.get(a[3].substring(1))),"UTF-8"):a[3]):"select 'ok' from dual";
 for(String s:sql.split(";\\s*\\n")){s=s.trim();if(s.endsWith(";"))s=s.substring(0,s.length()-1);if(s.isEmpty())continue;
  Statement st=c.createStatement();
  try{ if(st.execute(s)){ResultSet r=st.getResultSet();ResultSetMetaData m=r.getMetaData();int n=m.getColumnCount();
   StringBuilder h=new StringBuilder();for(int i=1;i<=n;i++)h.append(m.getColumnName(i)).append(i<n?" | ":"");System.out.println(h);
   int k=0;while(r.next()&&k++<500){StringBuilder b=new StringBuilder();for(int i=1;i<=n;i++)b.append(r.getString(i)).append(i<n?" | ":"");System.out.println(b);}
  }else System.out.println("rows: "+st.getUpdateCount());}catch(SQLException e){System.out.println("ERR: "+e.getMessage().trim());}
  System.out.println("--");}
 c.close();}}
