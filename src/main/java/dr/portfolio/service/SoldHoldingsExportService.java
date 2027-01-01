package dr.portfolio.service;

import java.io.PrintWriter;
import java.util.List;

import org.springframework.stereotype.Service;

import dr.portfolio.dto.AccountSoldTotals;
import dr.portfolio.dto.AccountSymbolTotals;
import dr.portfolio.dto.SoldHoldingView;

@Service
public class SoldHoldingsExportService {

    public void writeCsv(
            PrintWriter writer,
            List<SoldHoldingView> holdings,
            List<AccountSymbolTotals> symbolTotals,
            List<AccountSoldTotals> accountTotals
    ) {

        writer.println("Account,Symbol,Quantity Sold,Proceeds,Cost Basis,Gain,Short-Term Gain,Long-Term Gain,Dividends,TotalReturn,TotalReturn%");

        for (SoldHoldingView v : holdings) {
            writer.printf(
                "%s,%s,%d,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f%n",
                v.getAccountName(),
                v.getSymbol(),
                v.getQuantitySold(),
                v.getProceeds(),
                v.getCostBasis(),
                v.getGain(),
                v.getShortTermGain(),
                v.getLongTermGain(),
                v.getDividends(),
                v.getTotalReturn(),
                v.getTotalReturnPercent()
            );
        }

        writer.println();
        writer.println("Account Totals");
        writer.println("Account,Proceeds,Cost Basis,Gain,Short-Term Proceeds,Short-Term Cost Basis,Short-Term Gain,Long-Term Proceeds,Long-Term Cost Basis,Long-Term Gain,Dividends,TotalReturn,TotalReturn%");

        for (AccountSoldTotals t : accountTotals) {
            writer.printf(
                "%s,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f%n",
                t.getAccountName(),
                t.getTotalProceeds(),
                t.getTotalCostBasis(),
                t.getTotalGain(),
                t.getShortTermProceeds(),
                t.getShortTermCostBasis(),
                t.getShortTermGain(),
                t.getLongTermProceeds(),
                t.getLongTermCostBasis(),
                t.getLongTermGain(),
                t.getDividends(),
                t.getTotalReturn(),
                t.getTotalReturnPercent()
            );
        }
    }
}

