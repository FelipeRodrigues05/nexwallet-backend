package dev.labs.nexwallet.boleto.service;

import dev.labs.nexwallet.boleto.enums.BoletoStatus;
import dev.labs.nexwallet.boleto.model.Boleto;
import dev.labs.nexwallet.boleto.repository.BoletoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ExpireBoletoService {

    private final BoletoRepository boletoRepository;

    public void expireOverdue() {
        List<Boleto> overdueBoletos = boletoRepository.findByStatusAndDueDateBefore(
                BoletoStatus.PENDING, LocalDate.now()
        );

        overdueBoletos.forEach(boleto -> boleto.setStatus(BoletoStatus.EXPIRED));

        boletoRepository.saveAll(overdueBoletos);
    }
}
