package dr.portfolio.dto;

import java.math.BigDecimal;

public record SweepTotals(
        BigDecimal sweptTo,
        BigDecimal sweptFrom,
        BigDecimal netFutures) {}