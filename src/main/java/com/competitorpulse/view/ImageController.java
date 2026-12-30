package com.competitorpulse.view;

import com.competitorpulse.service.FeedService;
import com.competitorpulse.service.ImageStore;
import java.time.Duration;
import java.util.UUID;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** The saved images of posts, for logged-in people. */
@RestController
class ImageController {

    private final FeedService feed;
    private final ImageStore images;

    ImageController(FeedService feed, ImageStore images) {
        this.feed = feed;
        this.images = images;
    }

    @GetMapping("/post-images/{id}")
    ResponseEntity<Resource> image(@PathVariable UUID id) {
        return feed.post(id).filter(post -> post.imageType() != null)
                .<ResponseEntity<Resource>>map(post -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(post.imageType()))
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePrivate())
                        .body(new FileSystemResource(images.file(id))))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
