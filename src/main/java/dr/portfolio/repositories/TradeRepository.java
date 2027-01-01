package dr.portfolio.repositories;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import dr.portfolio.domain.Holding;
import dr.portfolio.domain.TradeType;
import dr.portfolio.domain.Trade;
import dr.portfolio.domain.User;

public interface TradeRepository extends JpaRepository<Trade, UUID> {
	
	Page<Trade> findByHolding_Account_Id(UUID accountId, Pageable pageable);
	
	List<Trade> findByHoldingOrderByTradeDateAscIdAsc(Holding holding);
	
	List<Trade> findByHoldingOrderByTradeDateDescIdAsc(Holding holding);
	
	List<Trade> findByHolding_IdOrderByTradeDateAscIdAsc(UUID id);
	
	Page<Trade> findByHolding_Account_IdAndSymbolContainingIgnoreCase(
	        UUID accountId,
	        String symbol,
	        Pageable pageable
	);
	
	@Query("""
	        SELECT t
	        FROM Trade t
	        JOIN t.holding h
	        WHERE h.account.id = :id
	        ORDER BY t.tradeDate
	    """)
	List<Trade> findAllTradesForAccount(@Param("id") UUID id);
		
	@Query("""
			SELECT t
			FROM Trade t
			JOIN t.holding h
			JOIN h.account a
			WHERE a.user = :user
			ORDER BY t.tradeDate, t.id
			""")
	List<Trade> findAllTradesForUserOrdered(User user); //@Param("username") String username);
	
	
	List<Trade> findAllByOrderByTradeDateAsc();
	
	@Query("""
	        select distinct t.symbol
	        from Trade t
	        where t.holding.account.id = :accountId
	    """)
	List<String> findDistinctSymbolsByAccountId(UUID accountId);

	/**
	 * Duplicate check for CSV import: same account, symbol, type, quantity
	 * and price with a trade date in [start, end) — callers pass one
	 * calendar day. Price compared with a small tolerance since it is a
	 * double column.
	 */
	@Query("""
	        SELECT COUNT(t) > 0
	        FROM Trade t
	        WHERE t.holding.account.id = :accountId
	          AND UPPER(t.symbol) = :symbol
	          AND t.tradeType = :tradeType
	          AND t.quantity = :quantity
	          AND ABS(t.price - :price) < 0.0001
	          AND t.tradeDate >= :start
	          AND t.tradeDate < :end
	    """)
	boolean existsDuplicateTrade(
	        @Param("accountId") UUID accountId,
	        @Param("symbol") String symbol,
	        @Param("tradeType") TradeType tradeType,
	        @Param("quantity") int quantity,
	        @Param("price") double price,
	        @Param("start") LocalDateTime start,
	        @Param("end") LocalDateTime end);

}
