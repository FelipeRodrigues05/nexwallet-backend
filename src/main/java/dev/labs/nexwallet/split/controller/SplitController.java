package dev.labs.nexwallet.split.controller;

import dev.labs.nexwallet.boleto.model.Boleto;
import dev.labs.nexwallet.boleto.repository.BoletoRepository;
import dev.labs.nexwallet.pix.repository.PixQrCodeRepository;
import dev.labs.nexwallet.split.dto.ChargeSplitResponseDTO;
import dev.labs.nexwallet.split.enums.ChargeType;
import dev.labs.nexwallet.split.service.SplitService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** A charge's split rules and how each of its payments was distributed. */
@RestController
@RequestMapping("/splits")
@RequiredArgsConstructor
public class SplitController {

    private final SplitService splitService;
    private final BoletoRepository boletoRepository;
    private final PixQrCodeRepository pixQrCodeRepository;

    @GetMapping("/boleto/{boletoId}")
    public ResponseEntity<ChargeSplitResponseDTO> boleto(@PathVariable Long boletoId) {
        return boletoRepository.findById(boletoId)
                .map(Boleto::getIssuerAccountId)
                .map(issuer -> ResponseEntity.ok(splitService.describe(ChargeType.BOLETO, boletoId.toString(), issuer)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/pix-qrcode/{qrCodeId}")
    @Transactional(readOnly = true)
    public ResponseEntity<ChargeSplitResponseDTO> pixQrCode(@PathVariable String qrCodeId) {
        return pixQrCodeRepository.findById(qrCodeId)
                .map(qr -> ResponseEntity.ok(splitService.describe(ChargeType.PIX_QRCODE, qrCodeId, qr.getAccount().getId())))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
