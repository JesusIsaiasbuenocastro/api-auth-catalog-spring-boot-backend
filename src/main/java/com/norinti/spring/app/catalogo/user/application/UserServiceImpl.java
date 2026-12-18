package com.norinti.spring.app.catalogo.user.application;

import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.norinti.spring.app.catalogo.security.Role;
import com.norinti.spring.app.catalogo.security.SessionRevoker;
import com.norinti.spring.app.catalogo.shared.exception.BusinessRuleException;
import com.norinti.spring.app.catalogo.shared.exception.ConflictException;
import com.norinti.spring.app.catalogo.shared.exception.ResourceNotFoundException;
import com.norinti.spring.app.catalogo.tenant.application.TenantService;
import com.norinti.spring.app.catalogo.tenant.application.TenantView;
import com.norinti.spring.app.catalogo.user.domain.User;
import com.norinti.spring.app.catalogo.user.domain.UserRepository;

@Service
public class UserServiceImpl implements UserService {

    private static final Logger log = LoggerFactory.getLogger(UserServiceImpl.class);
    /** Logger dedicado para filtrar/alertar acciones administrativas en el agregador de logs. */
    private static final Logger audit = LoggerFactory.getLogger("audit");

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TenantService tenantService;
    private final SessionRevoker sessionRevoker;

    public UserServiceImpl(UserRepository userRepository, PasswordEncoder passwordEncoder,
                           TenantService tenantService, SessionRevoker sessionRevoker) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.tenantService = tenantService;
        this.sessionRevoker = sessionRevoker;
    }

    @Override
    @Transactional
    public User create(CreateUserCommand cmd) {
        String username = normalize(cmd.username());
        String email = normalize(cmd.email());

        tenantService.requireActive(cmd.tenantId()); // el cliente debe existir y estar habilitado

        if (userRepository.existsByUsername(username)) {
            throw new ConflictException("El nombre de usuario ya está en uso.", "USERNAME_TAKEN");
        }
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("El correo ya está registrado.", "EMAIL_TAKEN");
        }

        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(cmd.password()));
        user.setEmail(email);
        user.setFullName(trimToNull(cmd.fullName()));
        user.setTenantId(cmd.tenantId());
        user.setRole(cmd.role() == null ? Role.USER : cmd.role());
        user.setEnabled(true);

        User saved = userRepository.save(user);
        audit.info("audit event=user.created id={} tenant={} username={} role={}", saved.getId(), saved.getTenantId(), saved.getUsername(), saved.getRole());
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public User getById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado."));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<User> findByUsername(String username) {
        return userRepository.findByUsername(normalize(username));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<User> findAll(String tenantCode, Pageable pageable) {
        Page<User> pageUsers;
        if(tenantCode == null){
            pageUsers = userRepository.findAll(pageable);
        }else{
            Optional<TenantView> tenant = tenantService.findByCode(tenantCode);
            if(tenant.isEmpty()){
               throw new ResourceNotFoundException("Cliente (tenant) no encontrado.") ;
            }
            pageUsers = userRepository.findByTenantId(tenant.get().id() , pageable);
            
        }

        return pageUsers; 
    }

    @Override
    @Transactional
    public User update(Long id, UpdateUserCommand cmd, Long actingUserId) {
        User user = getById(id);
        boolean sessionsMustClose = false;

        if (id.equals(actingUserId)) {
            if (cmd.role() != null && cmd.role() != Role.ADMIN) {
                throw new BusinessRuleException("No puedes quitarte a ti mismo el rol de administrador.", "SELF_DEMOTION");
            }
            if (Boolean.FALSE.equals(cmd.enabled())) {
                throw new BusinessRuleException("No puedes deshabilitar tu propia cuenta.", "SELF_DISABLE");
            }
        }

        if (cmd.email() != null) {
            String email = normalize(cmd.email());
            userRepository.findByEmail(email)
                    .filter(other -> !other.getId().equals(id))
                    .ifPresent(other -> {
                        throw new ConflictException("El correo ya está registrado.", "EMAIL_TAKEN");
                    });
            user.setEmail(email);
        }
        if (cmd.fullName() != null) {
            user.setFullName(trimToNull(cmd.fullName()));
        }
        if (cmd.tenantId() != null && !cmd.tenantId().equals(user.getTenantId())) {
            tenantService.requireActive(cmd.tenantId());
            user.setTenantId(cmd.tenantId());
            sessionsMustClose = true; // cambió de cliente: su token actual apunta al cliente anterior
        }
        if (cmd.role() != null) {
            if (cmd.role() != user.getRole()) {
                sessionsMustClose = true; // cambio de permisos: que vuelva a entrar con el rol nuevo
            }
            user.setRole(cmd.role());
        }
        if (cmd.enabled() != null) {
            if (!cmd.enabled()) {
                sessionsMustClose = true; // deshabilitado: sin acceso inmediato
            }
            user.setEnabled(cmd.enabled());
        }
        boolean passwordChanged = false;
        if (cmd.password() != null) {
            user.setPassword(passwordEncoder.encode(cmd.password()));
            passwordChanged = true;
            sessionsMustClose = true; // cambio/reset de contraseña: cierra las sesiones existentes
        }

        User saved = userRepository.save(user);
        if (sessionsMustClose) {
            sessionRevoker.revokeAllForUser(saved.getId());
        }
        audit.info("audit event=user.updated target={} tenant={} actor={} role={} enabled={} passwordChanged={}",
                saved.getId(), saved.getTenantId(), actingUserId, saved.getRole(), saved.isEnabled(), passwordChanged);
        return saved;
    }

    @Override
    @Transactional
    public void disable(Long id, Long actingUserId) {
        User user = getById(id);
        if (id.equals(actingUserId)) {
            throw new BusinessRuleException("No puedes deshabilitar tu propia cuenta.", "SELF_DISABLE");
        }
        user.setEnabled(false);
        userRepository.save(user);
        sessionRevoker.revokeAllForUser(id); // sus refresh tokens dejan de funcionar al instante
        audit.info("audit event=user.disabled target={} actor={}", id, actingUserId);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsAdmin() {
        return userRepository.existsByRole(Role.ADMIN);
    }

    private static String normalize(String value) {
        return value == null ? null : value.trim().toLowerCase();
    }

    private static String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
