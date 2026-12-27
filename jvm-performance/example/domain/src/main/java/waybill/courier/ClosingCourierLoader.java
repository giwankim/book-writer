package waybill.courier;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URLClassLoader;

public final class ClosingCourierLoader extends CourierLoader {
    public ClosingCourierLoader(String adapterClass) {
        super(adapterClass);
    }

    @Override
    public void unload(CourierAdapter adapter) {
        super.unload(adapter);
        var loader = (URLClassLoader) adapter.getClass().getClassLoader();
        try {
            loader.close();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
