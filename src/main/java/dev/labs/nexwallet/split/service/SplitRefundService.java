package dev.labs.nexwallet.split.service;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.AccountFundsService;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.boleto.repository.BoletoRepository;
import dev.labs.nexwallet.pix.repository.PixQrCodeRepository;
import dev.labs.nexwallet.split.dto.SplitRefundDTO;
import dev.labs.nexwallet.split.enums.ChargeType;
import dev.labs.nexwallet.split.model.SplitRefund;
import dev.labs.nexwallet.split.model.SplitRefundLeg;
import dev.labs.nexwallet.split.model.SplitSettlement;
import dev.labs.nexwallet.split.repository.SplitRefundRepository;
import dev.labs.nexwallet.split.repository.SplitSettlementRepository;
import dev.labs.nexwallet.transaction.dto.CreateTransactionDTO;
import dev.labs.nexwallet.transaction.enums.TransactionTypeEnum;
import dev.labs.nexwallet.transaction.service.CreateTransactionService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Refunds of split payments: the charge's issuer (the primary recipient) returns part or all
 * of a payment to its payer, and every recipient gives back in proportion to what it received
 * ({@link SplitCalculator#refundShares}).
 *
 * <p>The primary is liable for the whole refund: a recipient that cannot pay its share (no
 * longer holds the money, or its account is not active) has it paid by the primary, and the
 * leg records what that recipient now owes the primary. The payer is always refunded in full
 * or not at all.
 */
@Service
@RequiredArgsConstructor
public class SplitRefundService {

    private static final Logger log = LoggerFactory.getLogger(SplitRefundService.class);

    private final SplitSettlementRepository settlementRepository;
    private final SplitRefundRepository refundRepository;
    private final BoletoRepository boletoRepository;
    private final PixQrCodeRepository pixQrCodeRepository;
    private final FindAccountService findAccountService;
    private final AccountFundsService accountFundsService;
    private final CreateTransactionService createTransactionService;

    @Transactional
    public SplitRefund refund(SplitRefundDTO dto) {
        // Locked: two refunds of the same payment cannot both read the same refunded amounts.
        List<SplitSettlement> parts = settlementRepository.lockByPaymentReference(dto.paymentReference());
        if (parts.isEmpty()) {
            throw new IllegalArgumentException("No split payment with reference " + dto.paymentReference());
        }
        SplitSettlement first = parts.getFirst();
        Long primaryAccountId = primaryOf(first.getChargeType(), first.getChargeId());
        if (!primaryAccountId.equals(dto.requesterAccountId())) {
            throw new IllegalArgumentException("Only the charge's issuer can refund a split payment");
        }

        BigDecimal paid = parts.stream().map(SplitSettlement::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal alreadyRefunded = refundRepository.findByPaymentReferenceOrderByIdAsc(dto.paymentReference()).stream()
                .map(SplitRefund::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<SplitSettlement> recipients = parts.stream().filter(p -> !p.isPrimaryRecipient()).toList();
        List<SplitCalculator.RefundShare> shares = SplitCalculator.refundShares(dto.amount(), paid, alreadyRefunded,
                primaryAccountId, recipients.stream()
                        .map(p -> new SplitCalculator.Part(p.getRecipientAccountId(), p.getAmount(), p.getRefundedAmount()))
                        .toList());

        Long payerAccountId = first.getPayerAccountId();
        List<AccountFundsService.Collected> collected = accountFundsService.collectFunds(payerAccountId, primaryAccountId,
                shares.stream().map(s -> new AccountFundsService.Share(s.accountId(), s.amount())).toList());

        Map<Long, SplitSettlement> partByAccount = parts.stream()
                .collect(Collectors.toMap(SplitSettlement::getRecipientAccountId, Function.identity()));
        for (SplitCalculator.RefundShare share : shares) {
            SplitSettlement part = partByAccount.get(share.accountId());
            if (part == null) continue; // a primary the rules left no part of the payment
            // The primary may absorb more rounding cents than its part: it is liable for them.
            part.setRefundedAmount(part.getRefundedAmount().add(share.amount()).min(part.getAmount()));
        }

        SplitRefund refund = new SplitRefund();
        refund.setChargeType(first.getChargeType());
        refund.setChargeId(first.getChargeId());
        refund.setPaymentReference(dto.paymentReference());
        refund.setPayerAccountId(payerAccountId);
        refund.setPrimaryAccountId(primaryAccountId);
        refund.setAmount(dto.amount());
        refund.setReason(dto.reason());
        for (AccountFundsService.Collected c : collected) {
            SplitRefundLeg leg = new SplitRefundLeg();
            leg.setRecipientAccountId(c.accountId());
            leg.setShareAmount(c.share());
            leg.setDebitedAmount(c.debited());
            leg.setCoveredAmount(c.coveredByGuarantor());
            leg.setPrimaryRecipient(c.accountId().equals(primaryAccountId));
            refund.addLeg(leg);
        }
        SplitRefund saved = refundRepository.save(refund);

        String description = "SPLIT REFUND: " + dto.paymentReference();
        Account payer = findAccountService.getById(payerAccountId);
        createTransactionService.record(new CreateTransactionDTO(payer, TransactionTypeEnum.CREDIT, dto.amount(), description));
        for (AccountFundsService.Collected c : collected) {
            if (c.debited().signum() == 0) continue;
            createTransactionService.record(new CreateTransactionDTO(findAccountService.getById(c.accountId()),
                    TransactionTypeEnum.DEBIT, c.debited(), description));
        }
        BigDecimal covered = collected.stream().map(AccountFundsService.Collected::coveredByGuarantor)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        log.info("Split refund: reference={} amount={} legs={} coveredByPrimary={}", dto.paymentReference(),
                dto.amount(), collected.size(), covered);
        return saved;
    }

    @Transactional(readOnly = true)
    public List<SplitRefund> refundsOf(String paymentReference) {
        return refundRepository.findByPaymentReferenceOrderByIdAsc(paymentReference);
    }

    private Long primaryOf(ChargeType type, String chargeId) {
        return switch (type) {
            case BOLETO -> boletoRepository.findById(Long.valueOf(chargeId))
                    .orElseThrow(() -> new IllegalStateException("Boleto " + chargeId + " of a split payment is gone"))
                    .getIssuerAccountId();
            case PIX_QRCODE -> pixQrCodeRepository.findById(chargeId)
                    .orElseThrow(() -> new IllegalStateException("QR code " + chargeId + " of a split payment is gone"))
                    .getAccount().getId();
        };
    }
}
