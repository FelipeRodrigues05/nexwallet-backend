package dev.labs.nexwallet.domain.http.controller;

import dev.labs.nexwallet.domain.dto.account.AccountResponseDTO;
import dev.labs.nexwallet.domain.dto.account.DepositDTO;
import dev.labs.nexwallet.domain.dto.account.OpenAccountDTO;
import dev.labs.nexwallet.domain.dto.account.WithdrawDTO;
import dev.labs.nexwallet.domain.model.Account;
import dev.labs.nexwallet.domain.service.AccountService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(name = "account", path = "/account")
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accountService;

    @PostMapping("/open")
    public ResponseEntity<AccountResponseDTO> createAccount(@Valid @RequestBody OpenAccountDTO body) {
        Account account = this.accountService.openAccount(body);

        return ResponseEntity.status(HttpStatus.CREATED).body(new AccountResponseDTO(account));
    }

    @GetMapping("/{number}")
    public ResponseEntity<AccountResponseDTO> getAccount(@PathVariable("number") String number) {
        Account account = this.accountService.getAccountByNumber(number);

        return ResponseEntity.status(HttpStatus.OK).body(new AccountResponseDTO(account));
    }

    @PostMapping("/deposit")
    public ResponseEntity<AccountResponseDTO> deposit(@Valid @RequestBody DepositDTO body) {
        Account account = this.accountService.deposit(body);

        return ResponseEntity.status(HttpStatus.OK).body(new AccountResponseDTO(account));
    }

    @PostMapping("/withdraw")
    public ResponseEntity<AccountResponseDTO> withdraw(@Valid @RequestBody WithdrawDTO body) {
        Account account = this.accountService.withdraw(body);

        return ResponseEntity.status(HttpStatus.OK).body(new AccountResponseDTO(account));
    }
}
