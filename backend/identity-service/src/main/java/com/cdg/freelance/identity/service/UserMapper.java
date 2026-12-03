package com.cdg.freelance.identity.service;

import com.cdg.freelance.identity.dto.ParametreDto;
import com.cdg.freelance.identity.dto.TypeProjetDto;
import com.cdg.freelance.identity.dto.UserDto;
import com.cdg.freelance.identity.entity.Parametre;
import com.cdg.freelance.identity.entity.TypeProjet;
import com.cdg.freelance.identity.entity.Utilisateur;
import org.springframework.stereotype.Component;

@Component
public class UserMapper {

    public UserDto toUserDto(Utilisateur u, Long freelanceId) {
        if (u == null) return null;
        return new UserDto(u.getId(), u.getNom(), u.getPrenom(), u.getEmail(), u.getRole(), u.getActif(), freelanceId);
    }

    public UserInfo toUserInfo(Utilisateur u) {
        UserInfo info = new UserInfo(u.getNom(), u.getPrenom(), u.getEmail(), u.getRole(), u.getActif());
        info.setId(u.getId());
        return info;
    }

    public TypeProjetDto toTypeProjetDto(TypeProjet tp) {
        if (tp == null) return null;
        return new TypeProjetDto(tp.getId(), tp.getLibelle());
    }

    public ParametreDto toParametreDto(Parametre p) {
        if (p == null) return null;
        return new ParametreDto(p.getCle(), p.getValeur());
    }
}
