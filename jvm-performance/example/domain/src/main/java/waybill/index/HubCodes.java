package waybill.index;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Gives each hub code a small number. Not thread-safe. */
public final class HubCodes {
    private final Map<String, Integer> ids = new HashMap<>();
    private final List<String> codes = new ArrayList<>();

    public int idOf(String hub) {
        Integer id = ids.get(hub);
        if (id == null) {
            id = codes.size();
            ids.put(hub, id);
            codes.add(hub);
        }
        return id;
    }

    public String codeOf(int id) {
        return codes.get(id);
    }
}
