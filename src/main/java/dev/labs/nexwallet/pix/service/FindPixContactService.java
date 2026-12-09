package dev.labs.nexwallet.pix.service;

import dev.labs.nexwallet.pix.dto.PixContactResponseDTO;
import dev.labs.nexwallet.pix.repository.PixContactRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class FindPixContactService {

    private final PixContactRepository pixContactRepository;

    public List<PixContactResponseDTO> listByAccount(Long accountId) {
        return pixContactRepository.findAllByAccountIdOrderByTransferCountDesc(accountId)
                .stream()
                .map(PixContactResponseDTO::new)
                .toList();
    }
}
