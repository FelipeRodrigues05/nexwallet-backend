package dev.labs.nexwallet.pix.service;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.pix.dto.CreatePixContactDTO;
import dev.labs.nexwallet.pix.model.PixContact;
import dev.labs.nexwallet.pix.repository.PixContactRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AddPixContactService {

    private final PixContactRepository pixContactRepository;
    private final FindAccountService findAccountService;

    public PixContact add(CreatePixContactDTO data) {
        Account account = findAccountService.getById(data.accountId());

        PixContact contact = new PixContact();
        contact.setAccount(account);
        contact.setAlias(data.alias());
        contact.setPixKey(data.pixKey());

        return pixContactRepository.save(contact);
    }
}
