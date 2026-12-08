package dev.labs.nexwallet.domain.service;

import dev.labs.nexwallet.common.exception.PixContactNotFoundException;
import dev.labs.nexwallet.domain.dto.pix.CreatePixContactDTO;
import dev.labs.nexwallet.domain.dto.pix.PixContactResponseDTO;
import dev.labs.nexwallet.domain.dto.pix.UpdatePixContactDTO;
import dev.labs.nexwallet.domain.model.Account;
import dev.labs.nexwallet.domain.model.PixContact;
import dev.labs.nexwallet.domain.repository.PixContactRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class PixContactService {

    private final PixContactRepository pixContactRepository;
    private final AccountService accountService;

    public PixContact add(CreatePixContactDTO data) {
        Account account = accountService.getById(data.accountId());

        PixContact contact = new PixContact();
        contact.setAccount(account);
        contact.setAlias(data.alias());
        contact.setPixKey(data.pixKey());

        return pixContactRepository.save(contact);
    }

    public List<PixContactResponseDTO> listByAccount(Long accountId) {
        return pixContactRepository.findAllByAccountIdOrderByTransferCountDesc(accountId)
                .stream()
                .map(PixContactResponseDTO::new)
                .toList();
    }

    public PixContact updateAlias(Long id, Long accountId, UpdatePixContactDTO data) {
        PixContact contact = pixContactRepository.findByIdAndAccountId(id, accountId)
                .orElseThrow(() -> new PixContactNotFoundException("PIX contact not found: " + id));
        contact.setAlias(data.alias());
        return pixContactRepository.save(contact);
    }

    public void remove(Long id, Long accountId) {
        PixContact contact = pixContactRepository.findByIdAndAccountId(id, accountId)
                .orElseThrow(() -> new PixContactNotFoundException("PIX contact not found: " + id));
        pixContactRepository.delete(contact);
    }

    public void incrementTransferCount(Long accountId, String pixKey) {
        pixContactRepository.findByAccountIdAndPixKey(accountId, pixKey)
                .ifPresent(contact -> {
                    contact.setTransferCount(contact.getTransferCount() + 1);
                    pixContactRepository.save(contact);
                });
    }
}
