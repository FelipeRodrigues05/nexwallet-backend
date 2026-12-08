package dev.labs.nexwallet.boleto.service;

import dev.labs.nexwallet.boleto.model.Boleto;
import dev.labs.nexwallet.boleto.repository.BoletoRepository;
import dev.labs.nexwallet.common.utils.PageRequests;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class FindBoletoService {

    private final BoletoRepository boletoRepository;

    public Boleto getByCode(String code) {
        return boletoRepository.findByBoletoCode(code)
                .orElseThrow(() -> new IllegalArgumentException("Boleto not found: " + code));
    }

    public List<Boleto> listByIssuer(Long accountId, int page, int size) {
        return boletoRepository.findByIssuerAccountId(accountId, PageRequests.of(page, size, PageRequests.NEWEST_FIRST));
    }
}
