package com.affiliateLink.profile.internal.service.impliments;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.affiliateLink.common.DuplicateEmailException;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.profile.internal.dto.AdvertiserCreateRequest;
import com.affiliateLink.profile.internal.entity.Advertiser;
import com.affiliateLink.profile.internal.repository.AdvertiserRepository;
import com.affiliateLink.profile.internal.repository.ProfileRepository;
import com.affiliateLink.profile.internal.service.AdvertiserService;

import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AdvertiserServiceImpl implements AdvertiserService {

    private static final Logger log = LoggerFactory.getLogger(AdvertiserServiceImpl.class);

    private final AdvertiserRepository advertiserRepository;
    private final ProfileRepository profileRepository;
private final PasswordEncoder passwordEncoder; 

    public AdvertiserServiceImpl(AdvertiserRepository advertiserRepository, ProfileRepository profileRepository, PasswordEncoder passwordEncoder) {
        this.advertiserRepository = advertiserRepository;
        this.profileRepository = profileRepository;
        this.passwordEncoder = passwordEncoder; 
    }

    @Override
    @Transactional
    public Advertiser creaAdvertiser(AdvertiserCreateRequest request) {

        if (profileRepository.existsByEmail(request.email())) {
            // log.warn("Advertiser creation refused: email already used");
            log.atWarn()
                    .setMessage("Advertiser creation refused: email already used")
                    .addKeyValue("event", "advertiser.creation_refusee")
                    .addKeyValue("raison", "EMAIL_DEJA_UTILISE")
                    .log();
            throw new DuplicateEmailException();
        }

        Advertiser advertiser = new Advertiser(
                request.email(),
                passwordEncoder.encode(request.password()), 
                request.nomEntreprise(),
                request.secteur(),
                request.siteWeb()
                );
        Advertiser saved = advertiserRepository.save(advertiser);
        // log.info("Advertiser created: id={}", saved.getId());
        log.atInfo()
                .setMessage("Advertiser created: id={}")
                .addArgument(saved.getId())
                .addKeyValue("event", "advertiser.cree")
                .addKeyValue("profileId", saved.getId())
                .log();
        return saved;
    }

    @Override
    public List<Advertiser> findAll() {
        return advertiserRepository.findAll();
    }

    @Override
    public Advertiser findById(Long id) {
        return advertiserRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Advertiser introuvable avec l'id : " + id));
    }
}
