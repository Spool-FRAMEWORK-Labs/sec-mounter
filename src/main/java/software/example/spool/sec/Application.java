package software.example.spool.sec;

import software.spool.core.model.spool.SpoolNode;
import software.spool.core.model.vo.PartitionKey;
import software.spool.core.utils.polling.PollingPolicy;
import software.spool.infrastructure.PluginResolver;
import software.spool.infrastructure.spi.provider.PluginConfiguration;
import software.spool.infrastructure.spi.provider.bus.EventBusProvider;
import software.spool.infrastructure.spi.provider.dataLake.PartitionedReaderProvider;
import software.spool.infrastructure.spi.provider.datamart.DataMartWriterProvider;
import software.spool.mounter.api.Mounter;
import software.spool.mounter.api.adapter.AlwaysClosedWindowPolicy;
import software.spool.mounter.api.adapter.NoOpMountCheckpoint;
import software.spool.mounter.api.builder.MounterBuilderFactory;
import software.spool.mounter.api.model.GenericRecord;
import software.spool.mounter.api.port.ExtensionResolver;
import software.spool.mounter.api.port.MountTarget;

import java.io.IOException;
import java.time.LocalDate;

public class Application {
    private static final String DATA_LAKE_PATH = "D:/spool/datalake";

    public Application() throws IOException {
        SpoolNode node = SpoolNode.create();
        node.register(initializeMounter());
        node.start();
    }

    private Mounter initializeMounter() {
        return MounterBuilderFactory.<GenericRecord, byte[]>polling(
                PluginResolver.resolve(PartitionedReaderProvider.class,
                        PluginConfiguration.builder().with("path", DATA_LAKE_PATH).build()))
                .aggregatingWith(new SECCompanyFilingsMountAggregator())
                .mount()
                    .onTarget(MountTarget.transformation("SEC-Filings", buildYesterdayPartitionKey(), ExtensionResolver.fixed("json")))
                    .writingWith(PluginResolver.get(DataMartWriterProvider.class, "RAW_FILE_SYSTEM")
                            .create(PluginConfiguration.builder().with("path", DATA_LAKE_PATH).build()))
                    .partitioningWith((r, p, t) -> buildYesterdayPartitionKey())
                    .and()
                .checkpoint()
                    .windowPolicy(new AlwaysClosedWindowPolicy())
                    .checkpoint(new NoOpMountCheckpoint())
                    .and()
                .scheduling()
                    .pollingWith(PollingPolicy.ONCE)
                    .emittingWith(PluginResolver.resolve(EventBusProvider.class, PluginConfiguration.empty()))
                    .and()
                .build();
    }

    private static PartitionKey buildYesterdayPartitionKey() {
        LocalDate yesterday = LocalDate.now().minusDays(0);
        return PartitionKey.ofEntriesWithoutDate()
                .with("year", String.valueOf(yesterday.getYear()))
                .with("month", String.format("%02d", yesterday.getMonthValue()))
                .with("day", String.format("%02d", yesterday.getDayOfMonth()))
                .with("source", "SEC-EDGAR-Daily-Api")
                .build();
    }

    public static void run() throws IOException {
        new Application();
    }
}
