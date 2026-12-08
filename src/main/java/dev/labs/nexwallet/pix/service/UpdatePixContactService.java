package dev.labs.nexwallet.pix.service;

import dev.labs.nexwallet.common.exception.PixContactNotFoundException;
import dev.labs.nexwallet.pix.dto.UpdatePixContactDTO;
import dev.labs.nexwallet.pix.model.PixContact;
import dev.labs.nexwallet.pix.repository.PixContactRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class UpdatePixContactService {

    private final PixContactRepository pixContactRepository;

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
}
