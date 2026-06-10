package software.example.spool.sec;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import software.spool.mounter.api.model.AggregatedRecord;
import software.spool.mounter.api.model.GenericRecord;
import software.spool.mounter.api.port.MountAggregator;
import software.spool.mounter.api.port.PartitionedRecord;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class SECCompanyFilingsMountAggregator implements MountAggregator<byte[]> {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Override
    public Stream<AggregatedRecord<byte[]>> aggregate(Stream<PartitionedRecord<GenericRecord>> records) {
        List<PartitionedRecord<GenericRecord>> all = records
                .collect(Collectors.toList());
        if (all.isEmpty()) return Stream.empty();
        try {
            return Stream.of(buildDailyReport(all));
        } catch (Exception e) {
            return Stream.empty();
        }
    }

    private AggregatedRecord<byte[]> buildDailyReport(List<PartitionedRecord<GenericRecord>> all) throws Exception {
        GenericRecord representative = all.get(0).record();
        String filingDate = representative.getNested("payload").getString("file_date");

        Map<String, List<PartitionedRecord<GenericRecord>>> byCik = all.stream()
                .collect(Collectors.groupingBy(r -> extractCik(r.record())));

        ArrayNode companiesArray = MAPPER.createArrayNode();
        byCik.forEach((cik, filings) -> {
            filings.sort(Comparator.comparing(r -> r.record().getNested("payload").getString("file_date")));
            ArrayNode filingsArray = MAPPER.createArrayNode();
            for (PartitionedRecord<GenericRecord> f : filings) {
                String adsh = f.record().getNested("payload").getString("adsh");
                filingsArray.add(MAPPER.createObjectNode()
                        .put("accession_no", adsh)
                        .put("form_type", f.record().getNested("payload").getString("form"))
                        .put("link", buildLink(cik, adsh)));
            }
            ObjectNode company = MAPPER.createObjectNode();
            company.put("cik", cik);
            company.put("entity_name", extractEntityName(filings.get(0).record()));
            company.put("filing_count", filings.size());
            company.put("high_activity", filings.size() > 1);
            company.set("filings", filingsArray);
            companiesArray.add(company);
        });

        long highActivityCount = byCik.values().stream().filter(f -> f.size() > 1).count();
        ObjectNode report = MAPPER.createObjectNode();
        report.put("filing_date", filingDate);
        report.put("company_count", byCik.size());
        report.put("high_activity_companies", highActivityCount);
        report.set("companies", companiesArray);
        return new AggregatedRecord<>(representative, MAPPER.writeValueAsBytes(report));
    }

    private static String extractCik(GenericRecord record) {
        String raw = record.getNested("payload").getString("ciks");
        if (raw == null || raw.isEmpty()) return "unknown";
        return raw.replaceAll("[\\[\\]\"\\s]", "").split(",")[0];
    }

    private static String extractEntityName(GenericRecord record) {
        String raw = record.getNested("payload").getString("display_names");
        if (raw == null || raw.isEmpty()) return "Unknown";
        String first = raw.replaceAll("^\\[\"?|\"?]$", "").split("\",\"")[0];
        int idx = first.indexOf('(');
        return idx > 0 ? first.substring(0, idx).trim() : first.trim();
    }

    private static String buildLink(String cik, String adsh) {
        if (cik == null || adsh == null) return null;
        String cikNum = cik.replaceFirst("^0+", "");
        String adshNoDashes = adsh.replace("-", "");
        return "https://www.sec.gov/Archives/edgar/data/" + cikNum + "/" + adshNoDashes + "/" + adsh + "-index.htm";
    }
}
