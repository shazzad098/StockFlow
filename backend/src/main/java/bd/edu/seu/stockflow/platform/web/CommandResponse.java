package bd.edu.seu.stockflow.platform.web;

import bd.edu.seu.stockflow.platform.application.Intents.Result;
import java.net.URI;
import org.springframework.http.ResponseEntity;

public final class CommandResponse {
    private CommandResponse(){}
    public static <T> ResponseEntity<T> send(Result<T> result,String location) {
        var builder=ResponseEntity.status(result.status());
        if(location!=null)builder.location(URI.create("/api/v1/"+location));
        if(result.replay())builder.header("Idempotent-Replay","true");
        return builder.body(result.body());
    }
}
