package com.fitoherb.fitoherb_backend_v2.services;

import com.fitoherb.fitoherb_backend_v2.dtos.requests.PasswordUpdateReq;
import com.fitoherb.fitoherb_backend_v2.dtos.requests.UserReq;
import com.fitoherb.fitoherb_backend_v2.dtos.responses.UserRes;
import com.fitoherb.fitoherb_backend_v2.entities.User;
import com.fitoherb.fitoherb_backend_v2.enums.UserRole;
import com.fitoherb.fitoherb_backend_v2.exceptions.DatabaseOperationException;
import com.fitoherb.fitoherb_backend_v2.exceptions.ResourceAlreadyExistsException;
import com.fitoherb.fitoherb_backend_v2.exceptions.ResourceNotFoundException;
import com.fitoherb.fitoherb_backend_v2.mappers.UserMapper;
import com.fitoherb.fitoherb_backend_v2.repositories.UserRepository;
import com.fitoherb.fitoherb_backend_v2.utils.validations.ValidationConstants;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Objects;

@RequiredArgsConstructor
@Service
public class UserService {

    private final UserRepository userRepository;

    private final UserMapper userMapper;

    private final  PasswordEncoder passwordEncoder;

    private final RefreshTokenService refreshTokenService;

    private static final String USER_NOT_FOUND_MSG = "Usuário não encontrado com e-mail: ";

    public UserRes getUserByEmail(String email) {
        User user = this.userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException(USER_NOT_FOUND_MSG + email));
        return userMapper.entityToRes(user);
    }

    public Page<UserRes> getAllUsers(String search, int page, String sortField, String direction) {

        Sort.Direction sortDirection = direction.equalsIgnoreCase("DESC") ? Sort.Direction.DESC : Sort.Direction.ASC;

        Pageable pageable = PageRequest.of(page, 10, Sort.by(sortDirection, sortField));

        String searchTerm = (search == null) ? "" : search;
        Page<User> userPage = userRepository.findAllFiltered(searchTerm, pageable);

        return userPage.map(userMapper::entityToRes);
    }

    @Transactional
    public void updateUserByEmail(String email, UserReq userReq) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException(USER_NOT_FOUND_MSG + email));

        if (userReq.getCodVendedor() != null
                && userRepository.existsByCodVendedorAndIdNot(userReq.getCodVendedor(), user.getId())) {
            throw new ResourceAlreadyExistsException(ValidationConstants.MSG_COD_VENDEDOR_IN_USE);
        }

        UserRole previousRole = user.getRole();
        String previousCodVendedor = user.getCodVendedor();
        try {
            userMapper.updateEntityFromUserReq(userReq, user);
            userRepository.save(user);
        } catch (Exception e) {
            throw new DatabaseOperationException("Falha ao atualizar usuário no banco de dados.", e);
        }

        // S-03: claims de cargo/codigo mudaram — sessoes antigas nao podem ser renovadas.
        if (previousRole != user.getRole() || !Objects.equals(previousCodVendedor, user.getCodVendedor())) {
            refreshTokenService.revokeAllByUser(user.getId());
        }
    }

    @Transactional
    public void updatePasswordByEmail(String email, PasswordUpdateReq passwordUpdateReq) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException(USER_NOT_FOUND_MSG + email));

        String encryptedPassword = passwordEncoder.encode(passwordUpdateReq.getPassword());
        user.setPassword(encryptedPassword);

        try {
            userRepository.save(user);
        } catch (Exception e) {
            throw new DatabaseOperationException("Falha ao atualizar a senha.", e);
        }

        // S-03: troca de senha encerra todas as sessoes (refresh tokens) do usuario.
        refreshTokenService.revokeAllByUser(user.getId());
    }

    @Transactional
    public void deleteUserByEmail(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException(USER_NOT_FOUND_MSG + email));

        try {
            this.userRepository.delete(user);
        } catch (Exception e) {
            throw new DatabaseOperationException("Falha ao excluir usuário. Verifique se não há registros vinculados a esta conta.", e);
        }
    }
}
