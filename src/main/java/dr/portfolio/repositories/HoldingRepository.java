package dr.portfolio.repositories;

import java.util.List;
import java.util.Optional;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import dr.portfolio.domain.Holding;
import jakarta.persistence.LockModeType;

public interface HoldingRepository extends JpaRepository<Holding, UUID> {
	
	public List<Holding> findByAccount_Id(UUID id);
	
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<Holding> findByAccount_IdAndSymbol(UUID id, String symbol);

	@Query("select distinct h.symbol from Holding h")
    List<String> findAllDistinctSymbols();
	
	@Query("""
		    SELECT DISTINCT h.symbol
		    FROM Holding h
		    WHERE h.quantity > 0
		      AND h.type = 'STOCK'
		      AND h.symbol <> 'SWVXX'
		""")
	List<String> findAllDistinctOpenSymbols();
	
	Optional<Holding> findByAccountIdAndSymbol(UUID accountId, String symbol);
}


