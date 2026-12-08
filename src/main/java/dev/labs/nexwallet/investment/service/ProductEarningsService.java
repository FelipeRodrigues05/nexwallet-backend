package dev.labs.nexwallet.investment.service;

import dev.labs.nexwallet.common.utils.KeysetBatches;
import dev.labs.nexwallet.investment.model.InvestmentPosition;
import dev.labs.nexwallet.investment.repository.InvestmentPositionRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ProductEarningsService {

    private static final BigDecimal CDI_ANNUAL_RATE = new BigDecimal("0.1065");
    private static final int TRADING_DAYS_IN_YEAR = 252;

    private static final Logger log = LoggerFactory.getLogger(ProductEarningsService.class);

    private final InvestmentPositionRepository investmentPositionRepository;
    private final TransactionTemplate transactionTemplate;

    public void processDailyEarnings() {
        int processed = KeysetBatches.inTransactionPerBatch(
                transactionTemplate,
                KeysetBatches.DEFAULT_BATCH_SIZE,
                lastId -> investmentPositionRepository.findByActiveTrueAndIdGreaterThanOrderByIdAsc(
                        lastId, Limit.of(KeysetBatches.DEFAULT_BATCH_SIZE)),
                InvestmentPosition::getId,
                this::applyEarnings
        );
        log.info("Product earnings processed for {} active positions", processed);
    }

    private void applyEarnings(List<InvestmentPosition> positions) {
        positions.forEach(position -> {
            BigDecimal annualRate = position.getProduct().getAnnualRate();
            BigDecimal dailyRate = annualRate.divide(BigDecimal.valueOf(TRADING_DAYS_IN_YEAR), 10, RoundingMode.HALF_UP);
            BigDecimal dailyEarnings = position.getCurrentAmount().multiply(dailyRate)
                    .setScale(2, RoundingMode.HALF_UP);
            position.setCurrentAmount(position.getCurrentAmount().add(dailyEarnings));
        });

        investmentPositionRepository.saveAll(positions);
    }
}
