package bd.edu.seu.stockflow.platform.application;

import bd.edu.seu.stockflow.platform.web.Rejection;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.function.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class Intents {
    private final ObjectMapper mapper;
    private final JdbcTemplate db;

    public Intents(ObjectMapper mapper,JdbcTemplate db) {
        this.mapper=mapper.copy().enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);
        this.db=db;
    }

    public record Result<T>(T body,int status,boolean replay) {}

    public String json(Object value) {
        try {return mapper.writeValueAsString(value);}
        catch(JsonProcessingException e) {throw new IllegalStateException("Cannot encode intent",e);}
    }

    public <T> T read(String json,Class<T> type) {
        try {return mapper.readValue(json,type);}
        catch(JsonProcessingException e){throw new IllegalStateException("Cannot decode intent",e);}
    }

    public String hash(Object normalized) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(json(normalized).getBytes(StandardCharsets.UTF_8)));
        } catch(NoSuchAlgorithmException ex) {throw new IllegalStateException(ex);}
    }

    public static UUID key(String value) {
        try {
            var key=UUID.fromString(value==null?"":value);
            if(key.toString().equalsIgnoreCase(value))return key;
        } catch(IllegalArgumentException ignored) { }
        throw new Rejection(400,"MISSING_KEY","Provide a UUID Idempotency-Key.");
    }

    // The callback executes inside the caller's transaction. The subsequent SELECT sees the
    // winning insert after ON CONFLICT waits on a concurrent peer under READ COMMITTED.
    @Transactional(propagation=Propagation.MANDATORY)
    public <T> Result<T> execute(long actor,String operation,UUID key,Object normalized,Class<T> type,
                                 int status,ToLongFunction<T> identifier,LongConsumer authorizeReplay,Supplier<T> action) {
        if(key==null)throw new Rejection(400,"MISSING_KEY","Idempotency key required.");
        var hash=hash(normalized);
        var claim=db.queryForList("""
            insert into request_keys(actor_id,operation,intent_key,request_hash)
            values(?,?,?,?) on conflict do nothing returning id
            """,Long.class,actor,operation,key,hash);
        if(claim.isEmpty()) {
            return db.queryForObject("""
                select request_hash,result_id,response_status,response_json from request_keys
                where actor_id=? and operation=? and intent_key=?
                """,(r,i)->{
                    authorizeReplay.accept(r.getLong("result_id"));
                    if(!r.getString("request_hash").equals(hash))
                        throw new Rejection(409,"KEY_REUSED","This key belongs to a different request.");
                    return new Result<>(read(r.getString("response_json"),type),r.getInt("response_status"),true);
                },actor,operation,key);
        }
        T response=action.get();
        db.update("update request_keys set result_id=?,response_status=?,response_json=?::jsonb where id=?",
                identifier.applyAsLong(response),status,json(response),claim.getFirst());
        return new Result<>(response,status,false);
    }
}
