package dr.portfolio.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import dr.portfolio.domain.Account;
import dr.portfolio.domain.CashTransaction;
import dr.portfolio.domain.CashTransactionType;
import dr.portfolio.dto.CashLedgerRow;
import dr.portfolio.dto.CashSummary;
import dr.portfolio.dto.CashTransactionEdit;
import dr.portfolio.dto.SweepTotals;
import dr.portfolio.repositories.AccountRepository;
import dr.portfolio.repositories.CashTransactionRepository;
import dr.portfolio.repositories.TradeRepository;
import jakarta.transaction.Transactional;

@Service
@Transactional
public class CashTransactionService {

	private final CashTransactionRepository cashTransactionRepository;
	private final AccountRepository accountRepository;
	private final TradeRepository tradeRepository;

	public CashTransactionService(CashTransactionRepository cashTransactionRepository,
			AccountRepository accountRepository, TradeRepository tradeRepository) {

		this.cashTransactionRepository = cashTransactionRepository;
		this.accountRepository = accountRepository;
		this.tradeRepository = tradeRepository;
	}

	public SweepTotals getSweepTotals(UUID accountId) {

		BigDecimal sweptTo = BigDecimal.ZERO;
		BigDecimal sweptFrom = BigDecimal.ZERO;

		for (Object[] row : cashTransactionRepository.getSweepTotals(accountId)) {

			CashTransactionType type = (CashTransactionType) row[0];
			BigDecimal amount = (BigDecimal) row[1];

			switch (type) {
			
				case SWEEP_TO_FUTURES -> sweptTo = amount.abs();

				case SWEEP_FROM_FUTURES -> sweptFrom = amount.abs();
			
				default -> throw new IllegalArgumentException("Unexpected value: " + type);

			}
		}

		return new SweepTotals(sweptTo, sweptFrom, sweptTo.subtract(sweptFrom));
	}

	public List<CashTransaction> findForAccount(UUID accountId) {

		return cashTransactionRepository.findByAccountIdOrderByTransactionDateAsc(accountId);
	}

	public CashTransactionEdit getEditModel(UUID txnId) {
		CashTransaction tx = cashTransactionRepository.findById(txnId)
				.orElseThrow(() -> new IllegalArgumentException("Cash transaction not found"));

		CashTransactionEdit dto = new CashTransactionEdit();
		dto.setId(tx.getId());
		dto.setTransactionDate(tx.getTransactionDate());
		dto.setTransactionType(tx.getTransactionType());
		dto.setAmount(tx.getAmount().abs()); // if you store negatives for outflows
		dto.setSymbol(tx.getSymbol());
		dto.setDescription(tx.getDescription());
		return dto;
	}

	public void createCashTransaction(UUID accountId, LocalDateTime transactionDate, String symbol, BigDecimal amount,
			CashTransactionType transactionType, String description) {
		
		if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
			throw new IllegalArgumentException("Cash amount must be positive");
		}

		Account account = accountRepository.findById(accountId)
				.orElseThrow(() -> new IllegalArgumentException("Account not found: " + accountId));

		CashTransaction txn = new CashTransaction();
		txn.setAccount(account);
		txn.setTransactionDate(transactionDate);
		txn.setAmount(amount);
		txn.setTransactionType(transactionType);
		txn.setSymbol(blankToNull(symbol));
		txn.setDescription(blankToNull(description));

		// normalize sign (optional policy)
		txn.setAmount(applySign(transactionType, amount));

		cashTransactionRepository.save(txn);
	}

	public void editCashTransaction(UUID id, LocalDateTime transactionDate, CashTransactionType transactionType,
			BigDecimal amount, String symbol, String description) {
		
		CashTransaction txn = cashTransactionRepository.findById(id)
				.orElseThrow(() -> new IllegalArgumentException("Cash transaction not found"));

		if (!txn.isEditable()) {
			throw new IllegalStateException("This transaction is generated from trades and cannot be edited.");
		}

		txn.setTransactionDate(transactionDate);
		txn.setTransactionType(transactionType);
		txn.setSymbol(blankToNull(symbol));
		txn.setDescription(blankToNull(description));

		// normalize sign (optional policy)
		txn.setAmount(applySign(transactionType, amount));

		cashTransactionRepository.save(txn);
	}

	private BigDecimal applySign(CashTransactionType type, BigDecimal amount) {
		// choose your rule. Example:
		return switch (type) {
		case BUY, FEE, TRANSFER_OUT, SWEEP_TO_FUTURES, WITHDRAWAL, FEDERAL_WITHHOLDING -> amount.negate();
		default -> amount; // inflows
		};
	}

	private String blankToNull(String s) {
		return (s == null || s.isBlank()) ? null : s.trim();
	}

	public List<String> findSymbols(UUID accountId) {

		List<String> symbols = tradeRepository.findDistinctSymbolsByAccountId(accountId).stream()
				.filter(s -> !s.matches(".*\\d{6}[CP].*")).toList();

		return symbols;
	}

	public Page<CashLedgerRow> buildLedger(
			UUID accountId, 
			int page, 
			int size, 
			String symbol,
			CashTransactionType type) {

		Pageable pageable = PageRequest.of(page, size);

//		Page<CashTransaction> txPage;

//		if (symbol != null && !symbol.isBlank()) {
//			txPage = cashTransactionRepository.findByAccountIdAndSymbolOrderByTransactionDateDescIdDesc(accountId,
//					symbol.trim().toUpperCase(), pageable);
//		} else {
//			txPage = cashTransactionRepository.findByAccountIdOrderByTransactionDateDesc(accountId, pageable);
//		}

		String searchSymbol =
		       (symbol == null || symbol.isBlank())
		                    ? null
		                    : symbol.trim().toUpperCase();

		Page<CashTransaction> txPage =
		            cashTransactionRepository.searchLedger(
		                    accountId, searchSymbol, type, pageable);		
		
		List<CashTransaction> pageTxs = new ArrayList<>(txPage.getContent());

		if (pageTxs.isEmpty()) {
			return new PageImpl<>(List.of(), pageable, txPage.getTotalElements());
		}

		// Newest-first page returned by DB
		// Find oldest txn on this page
		CashTransaction oldestOnPage = pageTxs.get(pageTxs.size() - 1);

		BigDecimal startingBalance;
		if (symbol != null && !symbol.isBlank()) {
			startingBalance = cashTransactionRepository.sumAmountsByAccountAndSymbolBeforeDateAndId(accountId,
					symbol.trim().toUpperCase(), oldestOnPage.getTransactionDate(), oldestOnPage.getId());
		} else {
			startingBalance = cashTransactionRepository.sumAmountsBeforeDateAndId(accountId,
					oldestOnPage.getTransactionDate(), oldestOnPage.getId());
		}

		// Reverse to chronological order for running balance calculation
		Collections.reverse(pageTxs);

		List<CashLedgerRow> rows = new ArrayList<>();
		BigDecimal runningBalance = startingBalance;

		for (CashTransaction tx : pageTxs) {
			runningBalance = runningBalance.add(tx.getAmount());

			rows.add(new CashLedgerRow(tx.getId(), tx.getTransactionDate(), tx.getTransactionType(), tx.getSymbol(),
					tx.getDescription(), tx.getAmount(), runningBalance.doubleValue(), tx.isEditable()));
		}

		// Reverse back to newest-first for display
		Collections.reverse(rows);

		return new PageImpl<>(rows, pageable, txPage.getTotalElements());
	}

	public CashSummary calculateSummary(UUID accountId) {

		List<CashTransaction> txs = cashTransactionRepository.findByAccountIdOrderByTransactionDateAsc(accountId);

		double totalIn = 0.0;
		double totalOut = 0.0;

		for (CashTransaction tx : txs) {
			double amount = tx.getAmount().doubleValue();

			if (amount > 0) {
				totalIn += amount;
			} else {
				totalOut += Math.abs(amount);
			}
		}

		double currentBalance = totalIn - totalOut;

		// Starting balance is optional — set to 0 unless you
		// later add an OPENING_BALANCE transaction type
		double startingBalance = 0.0;
		
		LocalDateTime ytdStart = LocalDate.of(2026, 1, 1).atStartOfDay();
	    LocalDateTime ytdEnd = LocalDate.of(2027, 1, 1).atStartOfDay();
		BigDecimal sumDividends = cashTransactionRepository.sumByAccountAndTypeAndDateRange(accountId, 
													                                        CashTransactionType.DIVIDEND,
													                                        ytdStart, 
													                                        ytdEnd);
		BigDecimal sumInterest = cashTransactionRepository.sumByAccountAndTypeAndDateRange(accountId, 
  													                                       CashTransactionType.INTEREST,
  													                                       ytdStart, 
  													                                       ytdEnd);
		BigDecimal totalIncome = sumDividends.add(sumInterest);
		
		BigDecimal totalWithdrawals = cashTransactionRepository.sumByAccountAndTypeAndDateRange(accountId, 
																			                  CashTransactionType.WITHDRAWAL,
																			                  ytdStart, 
																			                  ytdEnd)
				.abs();

		return new CashSummary(round(startingBalance), round(totalIn), round(totalOut), round(currentBalance),
				               round(totalIncome.doubleValue()), round(totalWithdrawals.doubleValue()) );

	}

	private double round(double value) {
		return Math.round(value * 100.0) / 100.0;
	}


}