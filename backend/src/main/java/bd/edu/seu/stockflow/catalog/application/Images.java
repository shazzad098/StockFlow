package bd.edu.seu.stockflow.catalog.application;

import bd.edu.seu.stockflow.platform.web.Rejection;
import java.io.*;
import java.nio.file.*;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class Images {
    private final Path directory;
    private final JdbcTemplate db;
    public Images(@Value("${stockflow.storage}") String root,JdbcTemplate db) {
        directory=Path.of(root).toAbsolutePath().resolve("products");
        this.db=db;
    }
    public String save(long id,byte[] bytes) throws IOException {
        if(bytes.length>2_000_000 || bytes.length==0) throw Rejection.invalid();
        var key=UUID.randomUUID()+".png";
        try(var input=ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers=ImageIO.getImageReaders(input);
            if(!readers.hasNext()) throw Rejection.invalid();
            var reader=readers.next();
            try {
                if(!reader.getFormatName().matches("(?i)png|jpeg")) throw Rejection.invalid();
                reader.setInput(input);
                if((long)reader.getWidth(0)*reader.getHeight(0)>4_000_000) throw Rejection.invalid();
                var image=reader.read(0);
                Files.createDirectories(directory);
                ImageIO.write(image,"PNG",directory.resolve(key).toFile());
            } catch(javax.imageio.IIOException e) { throw Rejection.invalid(); }
            finally {reader.dispose();}
        }
        if(db.update("update products set image_key=?,version=version+1,updated_at=now() where id=?",key,id)!=1) {
            Files.deleteIfExists(directory.resolve(key));
            throw Rejection.missing();
        }
        return key;
    }

    public byte[] read(long id,boolean manager) throws IOException {
        var key=db.queryForList("select image_key from products where id=? and image_key is not null and (active or ?)",
                String.class,id,manager).stream().findFirst().orElseThrow(Rejection::missing);
        if(!key.matches("[a-f0-9-]{36}\\.png")) throw Rejection.missing();
        return Files.readAllBytes(directory.resolve(key));
    }
}
