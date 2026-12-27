package waybill.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import waybill.sample.SampleNetwork;

/** Archives one main hub's manifest at a time, taking turns. */
final class ArchiveJob implements Runnable {
    private final WaybillService service;
    private final Path directory;
    private int turn;

    ArchiveJob(WaybillService service, Path directory) {
        this.service = service;
        this.directory = directory;
    }

    @Override
    public void run() {
        String hub = SampleNetwork.hub(turn++ % SampleNetwork.MAIN_HUBS);
        try {
            Files.createDirectories(directory);
            Path file = directory.resolve(hub + ".csv.z");
            try (var archive = Files.newOutputStream(file)) {
                service.archiveManifest(hub, archive);
            }
        } catch (IOException e) {
            System.err.println("archive of " + hub + " failed: " + e);
        }
    }
}
