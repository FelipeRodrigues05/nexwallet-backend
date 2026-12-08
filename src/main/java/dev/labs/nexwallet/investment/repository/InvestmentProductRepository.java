package dev.labs.nexwallet.investment.repository;

import dev.labs.nexwallet.investment.enums.ProductType;
import dev.labs.nexwallet.investment.model.InvestmentProduct;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InvestmentProductRepository extends JpaRepository<InvestmentProduct, Long> {

    List<InvestmentProduct> findByActiveTrue();

    List<InvestmentProduct> findByTypeAndActiveTrue(ProductType type);
}
