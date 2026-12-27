package waybill.courier;

import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Loads a courier's adapter from its own jar, so it can be replaced. */
public class CourierLoader {
    private final String adapterClass;
    private final Set<CourierAdapter> active = ConcurrentHashMap.newKeySet();

    public CourierLoader(String adapterClass) {
        this.adapterClass = adapterClass;
    }

    public CourierAdapter load(Path jar) {
        try {
            var loader = new URLClassLoader(
                    new URL[] {jar.toUri().toURL()},
                    CourierAdapter.class.getClassLoader());
            var adapter = (CourierAdapter) loader.loadClass(adapterClass)
                    .getDeclaredConstructor().newInstance();
            active.add(adapter);
            return adapter;
        } catch (ReflectiveOperationException | MalformedURLException e) {
            throw new IllegalStateException("cannot load " + jar, e);
        }
    }

    public void unload(CourierAdapter adapter) {
        active.remove(adapter);
    }

    public int activeCount() {
        return active.size();
    }
}
