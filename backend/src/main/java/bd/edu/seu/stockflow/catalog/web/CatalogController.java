package bd.edu.seu.stockflow.catalog.web;

import bd.edu.seu.stockflow.catalog.application.*;
import bd.edu.seu.stockflow.catalog.application.Catalog.*;
import bd.edu.seu.stockflow.identity.domain.Actor;
import bd.edu.seu.stockflow.platform.web.PageResponse;
import bd.edu.seu.stockflow.platform.web.PageResponse.Window;
import jakarta.validation.Valid;
import java.io.IOException;
import java.net.URI;
import java.util.Map;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasAnyRole('ADMIN','MANAGER','CASHIER')")
public class CatalogController {
    private static final String MANAGE="hasAnyRole('ADMIN','MANAGER')";
    private final Catalog catalog;
    private final Images images;

    public CatalogController(Catalog catalog,Images images) {this.catalog=catalog; this.images=images;}

    private <T> ResponseEntity<T> created(String path,long id,T item) {
        return ResponseEntity.created(URI.create("/api/v1/"+path+"/"+id)).body(item);
    }

    @GetMapping("/{kind:categories|brands}")
    public PageResponse<Named> names(@PathVariable String kind,@RequestParam(defaultValue="0") int page,
                                     @RequestParam(defaultValue="20") int size) {
        return catalog.names(kind,new Window(page,size));
    }

    @PostMapping("/{kind:categories|brands}") @PreAuthorize(MANAGE)
    public ResponseEntity<Named> name(@AuthenticationPrincipal Actor actor,@PathVariable String kind,
                                      @RequestBody @Valid Name name) {
        var row=catalog.saveName(actor,kind,null,new ChangeName(0L,name.name(),true));
        return created(kind,row.id(),row);
    }

    @PatchMapping("/{kind:categories|brands}/{id}") @PreAuthorize(MANAGE)
    public Named rename(@AuthenticationPrincipal Actor actor,@PathVariable String kind,
                        @PathVariable long id,@RequestBody @Valid ChangeName body) {
        return catalog.saveName(actor,kind,id,body);
    }

    @GetMapping("/products")
    public PageResponse<Product> list(@AuthenticationPrincipal Actor actor,@RequestParam(required=false) String q,
            @RequestParam(required=false) Long brandId,@RequestParam(required=false) Long categoryId,
            @RequestParam(defaultValue="true") boolean active,@RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int size) {
        return catalog.products(actor,new Window(page,size),q,categoryId,brandId,active);
    }

    @GetMapping("/products/{id}")
    public Product get(@AuthenticationPrincipal Actor actor,@PathVariable long id) {
        return catalog.product(actor,id);
    }

    @PostMapping("/products") @PreAuthorize(MANAGE)
    public ResponseEntity<Product> create(@AuthenticationPrincipal Actor actor,@RequestBody @Valid Create body) {
        var result=catalog.create(actor,body);
        return created("products",result.id(),result);
    }

    @PatchMapping("/products/{id}") @PreAuthorize(MANAGE)
    public Product edit(@AuthenticationPrincipal Actor actor,@PathVariable long id,@RequestBody @Valid Edit body) {
        return catalog.edit(actor,id,body);
    }

    @PostMapping("/products/{id}/variants") @PreAuthorize(MANAGE)
    public ResponseEntity<Variant> add(@AuthenticationPrincipal Actor actor,@PathVariable long id,
                                       @RequestBody @Valid VariantInput body) {
        var variant=catalog.add(actor,id,body);
        return created("variants",variant.id(),variant);
    }

    @GetMapping("/variants")
    public PageResponse<Variant> find(@AuthenticationPrincipal Actor actor,@RequestParam(required=false) String q,
            @RequestParam(required=false) String sku,@RequestParam(required=false) String barcode,@RequestParam(required=false) Long warehouseId,
            @RequestParam(required=false) Long brandId,@RequestParam(required=false) Long categoryId,
            @RequestParam(defaultValue="false") boolean availableOnly,@RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int size) {
        return catalog.variants(actor,new Window(page,size),q,sku,barcode,warehouseId,availableOnly,categoryId,brandId);
    }

    @PatchMapping("/variants/{id}") @PreAuthorize(MANAGE)
    public Variant price(@AuthenticationPrincipal Actor actor,@PathVariable long id,@RequestBody @Valid Price body) {
        return catalog.price(actor,id,body);
    }

    @PostMapping(value="/products/{id}/image",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(MANAGE)
    public Map<String,String> upload(@PathVariable long id,@RequestParam MultipartFile image) throws IOException {
        return Map.of("imageKey",images.save(id,image.getBytes()));
    }

    @GetMapping(value="/products/{id}/image",produces=MediaType.IMAGE_PNG_VALUE)
    public byte[] image(@AuthenticationPrincipal Actor actor,@PathVariable long id) throws IOException {
        return images.read(id,actor.manages());
    }
}

