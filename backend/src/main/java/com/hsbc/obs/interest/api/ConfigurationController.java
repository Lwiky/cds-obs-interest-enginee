package com.hsbc.obs.interest.api;

import com.hsbc.obs.interest.domain.tier.SchemeValidator;
import com.hsbc.obs.interest.persistence.entity.AccountProfileEntity;
import com.hsbc.obs.interest.persistence.entity.FixingEntity;
import com.hsbc.obs.interest.persistence.entity.SchemeEntity;
import com.hsbc.obs.interest.persistence.entity.TierCellEntity;
import com.hsbc.obs.interest.persistence.TierCellRepository;
import com.hsbc.obs.interest.service.ConfigurationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api/v1")
public class ConfigurationController {

    private final ConfigurationService configuration;
    private final TierCellRepository tiers;

    public ConfigurationController(ConfigurationService configuration, TierCellRepository tiers) {
        this.configuration = configuration;
        this.tiers = tiers;
    }

    public record TierMatrixView(String schemeId, List<TierCellEntity> cells, SchemeValidator.Report validation) {
    }

    @GetMapping("/schemes")
    public List<SchemeEntity> schemes() {
        return configuration.schemeEntities();
    }

    @GetMapping("/schemes/{schemeId}/tiers")
    public TierMatrixView tiers(@PathVariable String schemeId) {
        if (tiers.findBySchemeIdOrderByTierIndexAsc(schemeId).isEmpty()) {
            throw new NoSuchElementException("Unknown scheme " + schemeId);
        }
        return new TierMatrixView(schemeId,
                tiers.findBySchemeIdOrderByTierIndexAsc(schemeId),
                configuration.validation(schemeId));
    }

    @GetMapping("/fixings")
    public List<FixingEntity> fixings() {
        return configuration.fixingEntities();
    }

    @GetMapping("/profiles/{accountId}")
    public AccountProfileEntity profile(@PathVariable String accountId) {
        return configuration.profile(accountId)
                .orElseThrow(() -> new NoSuchElementException("Unknown account " + accountId));
    }

    @GetMapping("/accounts")
    public List<AccountProfileEntity> accounts() {
        return configuration.accounts();
    }
}
