package dev.labs.nexwallet.split.service;

import dev.labs.nexwallet.account.enums.AccountStatusEnum;
import dev.labs.nexwallet.account.enums.AccountTypeEnum;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.AccountFundsService;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.split.dto.ChargeSplitResponseDTO;
import dev.labs.nexwallet.split.dto.SplitLeg;
import dev.labs.nexwallet.split.dto.SplitRuleDTO;
import dev.labs.nexwallet.split.enums.ChargeType;
import dev.labs.nexwallet.split.model.SplitRule;
import dev.labs.nexwallet.split.model.SplitSettlement;
import dev.labs.nexwallet.split.repository.SplitRuleRepository;
import dev.labs.nexwallet.split.repository.SplitSettlementRepository;
import dev.labs.nexwallet.transaction.dto.CreateTransactionDTO;
import dev.labs.nexwallet.transaction.enums.TransactionTypeEnum;
import dev.labs.nexwallet.transaction.service.CreateTransactionService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Split payments on charges (boletos and PIX QR codes).
 *
 * <p>The issuer sets the rules when emitting the charge and is the primary recipient: it gets
 * whatever the rules leave ({@link SplitCalculator}). When the charge is paid, the payer is
 * debited once and every recipient credited in one {@link AccountFundsService#distributeFunds}
 * call, which the compliance-engine screens as one movement; then each part is recorded in the
 * statements and in {@code split_settlements}.
 */
@Service
@RequiredArgsConstructor
public class SplitService {

    public static final int MAX_RECIPIENTS = 10;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final Logger log = LoggerFactory.getLogger(SplitService.class);

    private final SplitRuleRepository ruleRepository;
    private final SplitSettlementRepository settlementRepository;
    private final FindAccountService findAccountService;
    private final AccountFundsService accountFundsService;
    private final CreateTransactionService createTransactionService;

    /**
     * Validates and stores a charge's rules. {@code amount} is null for an open-value QR code:
     * fixed amounts are then checked against the amount paid, at payment time.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void saveRules(ChargeType type, String chargeId, Long primaryAccountId, BigDecimal amount,
                          List<SplitRuleDTO> rules) {
        if (rules == null || rules.isEmpty()) return;
        if (rules.size() > MAX_RECIPIENTS) {
            throw new IllegalArgumentException("A charge can be split among at most " + MAX_RECIPIENTS + " recipients");
        }
        Set<Long> seen = new HashSet<>();
        BigDecimal percentages = BigDecimal.ZERO;
        for (SplitRuleDTO rule : rules) {
            if (rule.accountId().equals(primaryAccountId)) {
                throw new IllegalArgumentException("The issuer receives the remainder and cannot be a split recipient");
            }
            if (!seen.add(rule.accountId())) {
                throw new IllegalArgumentException("Account " + rule.accountId() + " appears twice in the split");
            }
            if ((rule.percentage() == null) == (rule.amount() == null)) {
                throw new IllegalArgumentException("Each split rule needs either a percentage or an amount, not both");
            }
            Account recipient = findAccountService.getById(rule.accountId());
            if (recipient.getStatus() != AccountStatusEnum.ACTIVE || recipient.getType() != AccountTypeEnum.CHECKING) {
                throw new IllegalArgumentException("Split recipient " + rule.accountId() + " must be an active checking account");
            }
            if (rule.percentage() != null) percentages = percentages.add(rule.percentage());
        }
        if (percentages.compareTo(HUNDRED) > 0) {
            throw new IllegalArgumentException("Split percentages add up to more than 100%");
        }
        List<SplitCalculator.Rule> calculatorRules = toCalculator(rules);
        if (amount != null) {
            SplitCalculator.legs(amount, primaryAccountId, calculatorRules); // throws if they do not fit
        }

        for (int i = 0; i < rules.size(); i++) {
            SplitRuleDTO dto = rules.get(i);
            SplitRule rule = new SplitRule();
            rule.setChargeType(type);
            rule.setChargeId(chargeId);
            rule.setRecipientAccountId(dto.accountId());
            rule.setPercentage(dto.percentage());
            rule.setFixedAmount(dto.amount());
            rule.setPosition(i);
            ruleRepository.save(rule);
        }
    }

    /** What each recipient gets from a payment of {@code amount}; just the primary without rules. */
    public List<SplitLeg> legsFor(ChargeType type, String chargeId, Long primaryAccountId, BigDecimal amount) {
        List<SplitRule> rules = ruleRepository.findByChargeTypeAndChargeIdOrderByPositionAsc(type, chargeId);
        if (rules.isEmpty()) return List.of(new SplitLeg(primaryAccountId, amount, true));
        return SplitCalculator.legs(amount, primaryAccountId, rules.stream()
                .map(r -> new SplitCalculator.Rule(r.getRecipientAccountId(), r.getPercentage(), r.getFixedAmount()))
                .toList());
    }

    /**
     * Moves a charge payment from the payer to its recipients and records it. Without split
     * rules this is a plain transfer to the issuer, as before.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<SplitLeg> collect(ChargeType type, String chargeId, String paymentReference, Account payer,
                                  Account primary, BigDecimal amount, String payerDescription,
                                  String recipientDescription) {
        List<SplitLeg> legs = legsFor(type, chargeId, primary.getId(), amount);
        createTransactionService.record(new CreateTransactionDTO(payer, TransactionTypeEnum.DEBIT, amount, payerDescription));

        if (legs.size() == 1 && legs.getFirst().primary()) {
            accountFundsService.transferFunds(payer.getId(), primary.getId(), amount);
            createTransactionService.record(new CreateTransactionDTO(primary, TransactionTypeEnum.CREDIT, amount, recipientDescription));
            return legs;
        }

        accountFundsService.distributeFunds(payer.getId(), amount, legs.stream()
                .map(l -> new AccountFundsService.Credit(l.accountId(), l.amount()))
                .toList());
        for (SplitLeg leg : legs) {
            Account recipient = leg.primary() ? primary : findAccountService.getById(leg.accountId());
            createTransactionService.record(new CreateTransactionDTO(recipient, TransactionTypeEnum.CREDIT, leg.amount(),
                    recipientDescription + (leg.primary() ? "" : " (split)")));
            SplitSettlement settlement = new SplitSettlement();
            settlement.setChargeType(type);
            settlement.setChargeId(chargeId);
            settlement.setPaymentReference(paymentReference);
            settlement.setPayerAccountId(payer.getId());
            settlement.setRecipientAccountId(leg.accountId());
            settlement.setAmount(leg.amount());
            settlement.setPrimaryRecipient(leg.primary());
            settlementRepository.save(settlement);
        }
        log.info("Split payment: charge={}/{} reference={} amount={} recipients={}", type, chargeId, paymentReference,
                amount, legs.size());
        return legs;
    }

    public ChargeSplitResponseDTO describe(ChargeType type, String chargeId, Long primaryAccountId) {
        return new ChargeSplitResponseDTO(type.name(), chargeId, primaryAccountId,
                ruleRepository.findByChargeTypeAndChargeIdOrderByPositionAsc(type, chargeId).stream()
                        .map(ChargeSplitResponseDTO.Rule::of).toList(),
                settlementRepository.findByChargeTypeAndChargeIdOrderByIdAsc(type, chargeId).stream()
                        .map(ChargeSplitResponseDTO.Settlement::of).toList());
    }

    private static List<SplitCalculator.Rule> toCalculator(List<SplitRuleDTO> rules) {
        return rules.stream().map(r -> new SplitCalculator.Rule(r.accountId(), r.percentage(), r.amount())).toList();
    }
}
