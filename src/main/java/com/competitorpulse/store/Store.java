package com.competitorpulse.store;

import static org.eclipse.store.storage.types.Storage.ConfigurationBuilder;
import static org.eclipse.store.storage.types.Storage.FileProvider;

import com.competitorpulse.model.Competitor;
import com.competitorpulse.model.Post;
import com.competitorpulse.model.User;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Supplier;
import org.eclipse.serializer.reflect.ClassLoaderProvider;
import org.eclipse.store.storage.embedded.types.EmbeddedStorage;
import org.eclipse.store.storage.embedded.types.EmbeddedStorageManager;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The data, in an embedded EclipseStore. Services read and change it only inside {@link #locked}, and call
 * {@link #save} on every changed object or list: nothing is saved by itself.
 */
@Component
public class Store implements AutoCloseable {

    private final EmbeddedStorageManager manager;
    private final DataRoot root;

    public Store(@Value("${pulse.storage.dir}") Path directory) {
        // Our own class loader, as EclipseStore's default breaks when classes are loaded by another one (DevTools).
        ClassLoaderProvider classLoader = ClassLoaderProvider.New(DataRoot.class.getClassLoader());
        manager = EmbeddedStorage.Foundation(ConfigurationBuilder()
                        .setStorageFileProvider(FileProvider(directory.resolve("store"))))
                .onConnectionFoundation(connection -> connection.setClassLoaderProvider(classLoader))
                .start();
        if (manager.root() == null) {
            manager.setRoot(new DataRoot());
            manager.storeRoot();
        }
        root = (DataRoot) manager.root();
    }

    public synchronized <T> T locked(Supplier<T> work) {
        return work.get();
    }

    public synchronized void locked(Runnable work) {
        work.run();
    }

    public List<User> users() {
        return root.users;
    }

    public List<Competitor> competitors() {
        return root.competitors;
    }

    public List<Post> posts() {
        return root.posts;
    }

    public void save(Object changed) {
        manager.store(changed);
    }

    @Override
    public void close() {
        manager.shutdown();
    }
}
