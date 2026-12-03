package com.cdg.freelance.identity.service;

import com.cdg.freelance.identity.dto.LoginRequest;
import com.cdg.freelance.identity.dto.LoginResponse;
import com.cdg.freelance.identity.dto.UserDto;
import com.cdg.freelance.identity.entity.Role;
import com.cdg.freelance.identity.entity.Utilisateur;
import com.cdg.freelance.shared.exception.BusinessException;
import com.cdg.freelance.shared.exception.UnauthorizedException;
import com.cdg.freelance.identity.repository.UtilisateurRepository;
import com.cdg.freelance.identity.security.JwtService;
import com.cdg.freelance.identity.security.UserPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UtilisateurRepository utilisateurRepository;
    private final FreelanceProfiles freelanceProfiles;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final UserMapper mapper;

    public AuthService(UtilisateurRepository utilisateurRepository,
                       FreelanceProfiles freelanceProfiles,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       UserMapper mapper) {
        this.utilisateurRepository = utilisateurRepository;
        this.freelanceProfiles = freelanceProfiles;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        Utilisateur user = utilisateurRepository.findByEmail(request.getEmail().trim().toLowerCase())
                .orElseThrow(() -> new UnauthorizedException("Identifiants incorrects"));

        if (!Boolean.TRUE.equals(user.getActif())) {
            throw new UnauthorizedException("Ce compte utilisateur est désactivé");
        }

        if (!passwordEncoder.matches(request.getMotDePasse(), user.getMotDePasse())) {
            throw new UnauthorizedException("Identifiants incorrects");
        }

        Long freelanceId = null;
        if (user.getRole() == Role.FREELANCE) {
            freelanceId = freelanceProfiles.findFreelanceId(user.getId())
                    .orElse(null);
        }

        String token = jwtService.generateToken(user.getId(), user.getEmail(), user.getRole().name(), user.getNom(), user.getPrenom());
        UserDto userDto = mapper.toUserDto(user, freelanceId);

        return new LoginResponse(token, userDto);
    }

    @Transactional(readOnly = true)
    public UserDto getCurrentUser(UserPrincipal principal) {
        if (principal == null) {
            throw new UnauthorizedException("Utilisateur non authentifié");
        }
        Utilisateur user = utilisateurRepository.findById(principal.getId())
                .orElseThrow(() -> new BusinessException("Utilisateur introuvable"));

        Long freelanceId = null;
        if (user.getRole() == Role.FREELANCE) {
            freelanceId = freelanceProfiles.findFreelanceId(user.getId())
                    .orElse(null);
        }

        return mapper.toUserDto(user, freelanceId);
    }
}
