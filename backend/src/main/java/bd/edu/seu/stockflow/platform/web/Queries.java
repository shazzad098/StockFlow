package bd.edu.seu.stockflow.platform.web;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import java.util.*;

public class Queries {
    private final StringBuilder filters=new StringBuilder(" where true");
    private final List<Object> args=new ArrayList<>();
    private final JdbcTemplate db;

    public Queries(JdbcTemplate db) { this.db=db; }

    public Queries and(String predicate,Object... parameters) {
        filters.append(" and (").append(predicate).append(")");
        Collections.addAll(args,parameters);
        return this;
    }
    public Queries optional(String predicate,Object value) {
        return value==null?this:and(predicate,value);
    }
    public <T> PageResponse<T> page(PageResponse.Window window,String columns,String from,String order,RowMapper<T> mapper) {
        long total=db.queryForObject("select count(*) "+from+filters,Long.class,args.toArray());
        var values=new ArrayList<>(args);
        values.add(window.size());
        values.add(window.offset());
        return window.of(db.query("select "+columns+" "+from+filters+" order by "+order+" limit ? offset ?",
                mapper,values.toArray()),total);
    }
}
