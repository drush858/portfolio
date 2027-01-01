package dr.portfolio.dto;

import java.util.List;

public record ImportResult(
        int importedCount,
        List<String> errors,
        List<String> duplicates
) {
    public int duplicateCount() {
        return duplicates == null ? 0 : duplicates.size();
    }
}
