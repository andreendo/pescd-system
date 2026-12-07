
package br.ufscar.pescd.service;

import br.ufscar.pescd.dto.PublicUserResponse;
import br.ufscar.pescd.dto.UserForm;
import br.ufscar.pescd.entity.User;
import br.ufscar.pescd.enums.UserRole;
import br.ufscar.pescd.exception.DuplicateResourceException;
import br.ufscar.pescd.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.validation.BindingResult;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private BindingResult bindingResult;

    @InjectMocks
    private UserService userService;

    private UserRole validRole;

    @BeforeEach
    void setUp() {
        validRole = findValidRole();
    }

    @Test
    void findAllRetornaUsuariosOrdenados() {
        List<User> users = List.of(
                user(1L, "Ana", "ana@email.com", "ana"),
                user(2L, "Bruno", "bruno@email.com", "bruno")
        );

        when(userRepository.findAllByOrderByFullNameAsc())
                .thenReturn(users);

        List<User> result = userService.findAll();

        assertThat(result)
                .hasSize(2)
                .containsExactlyElementsOf(users);

        verify(userRepository).findAllByOrderByFullNameAsc();
    }

    @Test
    void findAllRetornaListaVaziaQuandoNaoExistemUsuarios() {
        when(userRepository.findAllByOrderByFullNameAsc())
                .thenReturn(List.of());

        List<User> result = userService.findAll();

        assertThat(result).isEmpty();

        verify(userRepository).findAllByOrderByFullNameAsc();
    }

    @Test
    void findAllPublicConverteUsuariosParaRespostasPublicas() {
        List<User> users = List.of(
                user(1L, "Ana", "ana@email.com", "ana"),
                user(2L, "Bruno", "bruno@email.com", "bruno")
        );

        when(userRepository.findAllByOrderByFullNameAsc())
                .thenReturn(users);

        List<PublicUserResponse> result = userService.findAllPublic();

        assertThat(result).hasSize(2);

        assertPublicResponse(
                result.get(0),
                1L,
                "Ana",
                "ana@email.com",
                "ana"
        );

        assertPublicResponse(
                result.get(1),
                2L,
                "Bruno",
                "bruno@email.com",
                "bruno"
        );

        verify(userRepository).findAllByOrderByFullNameAsc();
    }

    @Test
    void findAllPublicRetornaListaVaziaQuandoNaoExistemUsuarios() {
        when(userRepository.findAllByOrderByFullNameAsc())
                .thenReturn(List.of());

        List<PublicUserResponse> result = userService.findAllPublic();

        assertThat(result).isEmpty();
    }

    @Test
    void findByIdRetornaUsuarioQuandoEncontrado() {
        User user = user(1L, "Ana", "ana@email.com", "ana");

        when(userRepository.findById(1L))
                .thenReturn(Optional.of(user));

        User result = userService.findById(1L);

        assertThat(result).isSameAs(user);

        verify(userRepository).findById(1L);
    }

    @Test
    void findByIdLancaExcecaoQuandoUsuarioNaoExiste() {
        when(userRepository.findById(99L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.findById(99L))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("Usuário não encontrado.");

        verify(userRepository).findById(99L);
    }

    @Test
    void findPublicByIdRetornaRespostaPublica() {
        User user = user(1L, "Ana", "ana@email.com", "ana");

        when(userRepository.findById(1L))
                .thenReturn(Optional.of(user));

        PublicUserResponse result = userService.findPublicById(1L);

        assertPublicResponse(
                result,
                1L,
                "Ana",
                "ana@email.com",
                "ana"
        );

        verify(userRepository).findById(1L);
    }

    @Test
    void findPublicByIdLancaExcecaoQuandoUsuarioNaoExiste() {
        when(userRepository.findById(99L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.findPublicById(99L))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("Usuário não encontrado.");
    }

    @Test
    void toFormConverteUsuarioParaFormulario() {
        User user = user(1L, "Ana", "ana@email.com", "ana");

        UserForm result = userService.toForm(user);

        assertThat(result.getId()).isEqualTo(1L);
        assertThat(result.getFullName()).isEqualTo("Ana");
        assertThat(result.getEmail()).isEqualTo("ana@email.com");
        assertThat(result.getUsername()).isEqualTo("ana");
        assertThat(result.getRole()).isEqualTo(validRole);
    }

    @Test
    void validateBusinessRulesRetornaTrueQuandoDadosSaoValidosNaCriacao() {
        UserForm form = validForm();

        when(userRepository.existsByEmail(form.getEmail()))
                .thenReturn(false);

        when(userRepository.existsByUsername(form.getUsername()))
                .thenReturn(false);

        when(bindingResult.hasErrors())
                .thenReturn(false);

        boolean result = userService.validateBusinessRules(
                form,
                bindingResult,
                false
        );

        assertThat(result).isTrue();

        verify(userRepository).existsByEmail(form.getEmail());
        verify(userRepository).existsByUsername(form.getUsername());

        verify(bindingResult, never())
                .rejectValue(any(), any(), any(String.class));
    }

    @Test
    void validateBusinessRulesIdentificaEmailDuplicadoNaCriacao() {
        UserForm form = validForm();

        when(userRepository.existsByEmail(form.getEmail()))
                .thenReturn(true);

        when(userRepository.existsByUsername(form.getUsername()))
                .thenReturn(false);

        when(bindingResult.hasErrors())
                .thenReturn(true);

        boolean result = userService.validateBusinessRules(
                form,
                bindingResult,
                false
        );

        assertThat(result).isFalse();

        verify(bindingResult).rejectValue(
                "email",
                "duplicate",
                "Já existe um usuário com este e-mail."
        );
    }

    @Test
    void validateBusinessRulesIdentificaUsernameDuplicadoNaCriacao() {
        UserForm form = validForm();

        when(userRepository.existsByEmail(form.getEmail()))
                .thenReturn(false);

        when(userRepository.existsByUsername(form.getUsername()))
                .thenReturn(true);

        when(bindingResult.hasErrors())
                .thenReturn(true);

        boolean result = userService.validateBusinessRules(
                form,
                bindingResult,
                false
        );

        assertThat(result).isFalse();

        verify(bindingResult).rejectValue(
                "username",
                "duplicate",
                "Já existe um usuário com este nome de usuário."
        );
    }

    @Test
    void validateBusinessRulesIdentificaEmailEUsernameDuplicadosNaCriacao() {
        UserForm form = validForm();

        when(userRepository.existsByEmail(form.getEmail()))
                .thenReturn(true);

        when(userRepository.existsByUsername(form.getUsername()))
                .thenReturn(true);

        when(bindingResult.hasErrors())
                .thenReturn(true);

        boolean result = userService.validateBusinessRules(
                form,
                bindingResult,
                false
        );

        assertThat(result).isFalse();

        verify(bindingResult).rejectValue(
                "email",
                "duplicate",
                "Já existe um usuário com este e-mail."
        );

        verify(bindingResult).rejectValue(
                "username",
                "duplicate",
                "Já existe um usuário com este nome de usuário."
        );
    }

    @Test
    void validateBusinessRulesIdentificaSenhaObrigatoriaNaCriacao() {
        UserForm form = validForm();
        form.setPassword(null);

        when(userRepository.existsByEmail(form.getEmail()))
                .thenReturn(false);

        when(userRepository.existsByUsername(form.getUsername()))
                .thenReturn(false);

        when(bindingResult.hasErrors())
                .thenReturn(true);

        boolean result = userService.validateBusinessRules(
                form,
                bindingResult,
                false
        );

        assertThat(result).isFalse();

        verify(bindingResult).rejectValue(
                "password",
                "required",
                "A senha é obrigatória."
        );
    }

    @Test
    void validateBusinessRulesIdentificaSenhaEmBrancoNaCriacao() {
        UserForm form = validForm();
        form.setPassword("   ");

        when(userRepository.existsByEmail(form.getEmail()))
                .thenReturn(false);

        when(userRepository.existsByUsername(form.getUsername()))
                .thenReturn(false);

        when(bindingResult.hasErrors())
                .thenReturn(true);

        boolean result = userService.validateBusinessRules(
                form,
                bindingResult,
                false
        );

        assertThat(result).isFalse();

        verify(bindingResult).rejectValue(
                "password",
                "required",
                "A senha é obrigatória."
        );
    }

    @Test
    void validateBusinessRulesIdentificaSenhaComMenosDeSeisCaracteres() {
        UserForm form = validForm();
        form.setPassword("12345");

        when(userRepository.existsByEmail(form.getEmail()))
                .thenReturn(false);

        when(userRepository.existsByUsername(form.getUsername()))
                .thenReturn(false);

        when(bindingResult.hasErrors())
                .thenReturn(true);

        boolean result = userService.validateBusinessRules(
                form,
                bindingResult,
                false
        );

        assertThat(result).isFalse();

        verify(bindingResult).rejectValue(
                "password",
                "size",
                "A senha deve ter pelo menos 6 caracteres."
        );
    }

    @Test
    void validateBusinessRulesRejeitaPerfilAlunoNaCriacao() {
        UserForm form = validForm();
        form.setRole(UserRole.ALUNO);

        when(userRepository.existsByEmail(form.getEmail()))
                .thenReturn(false);

        when(userRepository.existsByUsername(form.getUsername()))
                .thenReturn(false);

        when(bindingResult.hasErrors())
                .thenReturn(true);

        boolean result = userService.validateBusinessRules(
                form,
                bindingResult,
                false
        );

        assertThat(result).isFalse();

        verify(bindingResult).rejectValue(
                "role",
                "invalid",
                "O perfil deve ser Administrador, Secretário ou Professor."
        );
    }

    @Test
    void validateBusinessRulesRetornaTrueQuandoDadosSaoValidosNaEdicao() {
        UserForm form = validForm();
        form.setId(1L);

        when(userRepository.existsByEmailAndIdNot(form.getEmail(), 1L))
                .thenReturn(false);

        when(userRepository.existsByUsernameAndIdNot(form.getUsername(), 1L))
                .thenReturn(false);

        when(bindingResult.hasErrors())
                .thenReturn(false);

        boolean result = userService.validateBusinessRules(
                form,
                bindingResult,
                true
        );

        assertThat(result).isTrue();

        verify(userRepository).existsByEmailAndIdNot(form.getEmail(), 1L);
        verify(userRepository).existsByUsernameAndIdNot(form.getUsername(), 1L);

        verify(userRepository, never()).existsByEmail(any());
        verify(userRepository, never()).existsByUsername(any());
    }

    @Test
    void validateBusinessRulesIdentificaEmailDuplicadoNaEdicao() {
        UserForm form = validForm();
        form.setId(1L);

        when(userRepository.existsByEmailAndIdNot(form.getEmail(), 1L))
                .thenReturn(true);

        when(userRepository.existsByUsernameAndIdNot(form.getUsername(), 1L))
                .thenReturn(false);

        when(bindingResult.hasErrors())
                .thenReturn(true);

        boolean result = userService.validateBusinessRules(
                form,
                bindingResult,
                true
        );

        assertThat(result).isFalse();

        verify(bindingResult).rejectValue(
                "email",
                "duplicate",
                "Já existe um usuário com este e-mail."
        );
    }

    @Test
    void validateBusinessRulesIdentificaUsernameDuplicadoNaEdicao() {
        UserForm form = validForm();
        form.setId(1L);

        when(userRepository.existsByEmailAndIdNot(form.getEmail(), 1L))
                .thenReturn(false);

        when(userRepository.existsByUsernameAndIdNot(form.getUsername(), 1L))
                .thenReturn(true);

        when(bindingResult.hasErrors())
                .thenReturn(true);

        boolean result = userService.validateBusinessRules(
                form,
                bindingResult,
                true
        );

        assertThat(result).isFalse();

        verify(bindingResult).rejectValue(
                "username",
                "duplicate",
                "Já existe um usuário com este nome de usuário."
        );
    }

    @Test
    void validateBusinessRulesPermiteSenhaVaziaNaEdicao() {
        UserForm form = validForm();
        form.setId(1L);
        form.setPassword("");

        when(userRepository.existsByEmailAndIdNot(form.getEmail(), 1L))
                .thenReturn(false);

        when(userRepository.existsByUsernameAndIdNot(form.getUsername(), 1L))
                .thenReturn(false);

        when(bindingResult.hasErrors())
                .thenReturn(false);

        boolean result = userService.validateBusinessRules(
                form,
                bindingResult,
                true
        );

        assertThat(result).isTrue();
    }

    @Test
    void validateBusinessRulesRejeitaSenhaCurtaNaEdicao() {
        UserForm form = validForm();
        form.setId(1L);
        form.setPassword("12345");

        when(userRepository.existsByEmailAndIdNot(form.getEmail(), 1L))
                .thenReturn(false);

        when(userRepository.existsByUsernameAndIdNot(form.getUsername(), 1L))
                .thenReturn(false);

        when(bindingResult.hasErrors())
                .thenReturn(true);

        boolean result = userService.validateBusinessRules(
                form,
                bindingResult,
                true
        );

        assertThat(result).isFalse();

        verify(bindingResult).rejectValue(
                "password",
                "size",
                "A senha deve ter pelo menos 6 caracteres."
        );
    }

    @Test
    void createSalvaUsuarioComSenhaCriptografada() {
        UserForm form = validForm();

        when(passwordEncoder.encode("senha123"))
                .thenReturn("senha-criptografada");

        userService.create(form);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);

        verify(userRepository).save(captor.capture());

        User savedUser = captor.getValue();

        assertThat(savedUser.getFullName()).isEqualTo(form.getFullName());
        assertThat(savedUser.getEmail()).isEqualTo(form.getEmail());
        assertThat(savedUser.getUsername()).isEqualTo(form.getUsername());
        assertThat(savedUser.getRole()).isEqualTo(form.getRole());
        assertThat(savedUser.getPassword()).isEqualTo("senha-criptografada");

        verify(passwordEncoder).encode("senha123");
    }

    @Test
    void createFromApiCriaUsuarioERetornaRespostaPublica() {
        UserForm form = validForm();

        when(userRepository.existsByEmail(form.getEmail()))
                .thenReturn(false);

        when(userRepository.existsByUsername(form.getUsername()))
                .thenReturn(false);

        when(passwordEncoder.encode("senha123"))
                .thenReturn("senha-criptografada");

        when(userRepository.save(any(User.class)))
                .thenAnswer(invocation -> {
                    User user = invocation.getArgument(0);
                    user.setId(10L);
                    return user;
                });

        PublicUserResponse response = userService.createFromApi(form);

        assertPublicResponse(
                response,
                10L,
                form.getFullName(),
                form.getEmail(),
                form.getUsername()
        );

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);

        verify(userRepository).save(captor.capture());

        assertThat(captor.getValue().getPassword())
                .isEqualTo("senha-criptografada");
    }

    @Test
    void createFromApiLancaExcecaoQuandoEmailJaExiste() {
        UserForm form = validForm();

        when(userRepository.existsByEmail(form.getEmail()))
                .thenReturn(true);

        assertThatThrownBy(() -> userService.createFromApi(form))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Já existe um usuário com este e-mail.");

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void createFromApiLancaExcecaoQuandoUsernameJaExiste() {
        UserForm form = validForm();

        when(userRepository.existsByEmail(form.getEmail()))
                .thenReturn(false);

        when(userRepository.existsByUsername(form.getUsername()))
                .thenReturn(true);

        assertThatThrownBy(() -> userService.createFromApi(form))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Já existe um usuário com este nome de usuário.");

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void createFromApiLancaExcecaoQuandoSenhaNaoInformada() {
        UserForm form = validForm();
        form.setPassword(null);

        assertThatThrownBy(() -> userService.createFromApi(form))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("A senha é obrigatória.");

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void createFromApiLancaExcecaoQuandoSenhaForCurta() {
        UserForm form = validForm();
        form.setPassword("12345");

        assertThatThrownBy(() -> userService.createFromApi(form))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("A senha deve ter pelo menos 6 caracteres.");

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void createFromApiLancaExcecaoQuandoPerfilForAluno() {
        UserForm form = validForm();
        form.setRole(UserRole.ALUNO);

        assertThatThrownBy(() -> userService.createFromApi(form))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("O perfil deve ser Administrador, Secretário ou Professor.");

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void updateAlteraDadosDoUsuarioSemAlterarSenhaQuandoSenhaNaoInformada() {
        User existingUser = user(
                1L,
                "Nome antigo",
                "antigo@email.com",
                "antigo"
        );

        existingUser.setPassword("senha-anterior");

        UserForm form = validForm();
        form.setId(1L);
        form.setPassword(null);

        when(userRepository.findById(1L))
                .thenReturn(Optional.of(existingUser));

        userService.update(form);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);

        verify(userRepository).save(captor.capture());

        User updatedUser = captor.getValue();

        assertThat(updatedUser.getFullName()).isEqualTo(form.getFullName());
        assertThat(updatedUser.getEmail()).isEqualTo(form.getEmail());
        assertThat(updatedUser.getUsername()).isEqualTo(form.getUsername());
        assertThat(updatedUser.getRole()).isEqualTo(form.getRole());
        assertThat(updatedUser.getPassword()).isEqualTo("senha-anterior");

        verify(passwordEncoder, never()).encode(any());
    }

    @Test
    void updateAlteraSenhaQuandoNovaSenhaInformada() {
        User existingUser = user(
                1L,
                "Nome antigo",
                "antigo@email.com",
                "antigo"
        );

        existingUser.setPassword("senha-anterior");

        UserForm form = validForm();
        form.setId(1L);
        form.setPassword("novaSenha123");

        when(userRepository.findById(1L))
                .thenReturn(Optional.of(existingUser));

        when(passwordEncoder.encode("novaSenha123"))
                .thenReturn("nova-senha-criptografada");

        userService.update(form);

        assertThat(existingUser.getPassword())
                .isEqualTo("nova-senha-criptografada");

        verify(passwordEncoder).encode("novaSenha123");
        verify(userRepository).save(existingUser);
    }

    @Test
    void updateLancaExcecaoQuandoUsuarioNaoExiste() {
        UserForm form = validForm();
        form.setId(99L);

        when(userRepository.findById(99L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.update(form))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("Usuário não encontrado.");

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void updateFromApiAtualizaUsuarioERetornaRespostaPublica() {
        User existingUser = user(
                1L,
                "Nome antigo",
                "antigo@email.com",
                "antigo"
        );

        UserForm form = validForm();
        form.setId(1L);
        form.setPassword("");

        when(userRepository.existsByEmailAndIdNot(form.getEmail(), 1L))
                .thenReturn(false);

        when(userRepository.existsByUsernameAndIdNot(form.getUsername(), 1L))
                .thenReturn(false);

        when(userRepository.findById(1L))
                .thenReturn(Optional.of(existingUser));

        when(userRepository.save(existingUser))
                .thenReturn(existingUser);

        PublicUserResponse response = userService.updateFromApi(form);

        assertPublicResponse(
                response,
                1L,
                form.getFullName(),
                form.getEmail(),
                form.getUsername()
        );

        verify(userRepository).save(existingUser);
    }

    @Test
    void updateFromApiLancaExcecaoQuandoEmailJaExiste() {
        UserForm form = validForm();
        form.setId(1L);

        when(userRepository.existsByEmailAndIdNot(form.getEmail(), 1L))
                .thenReturn(true);

        assertThatThrownBy(() -> userService.updateFromApi(form))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Já existe um usuário com este e-mail.");

        verify(userRepository, never()).findById(any());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void updateFromApiLancaExcecaoQuandoUsernameJaExiste() {
        UserForm form = validForm();
        form.setId(1L);

        when(userRepository.existsByEmailAndIdNot(form.getEmail(), 1L))
                .thenReturn(false);

        when(userRepository.existsByUsernameAndIdNot(form.getUsername(), 1L))
                .thenReturn(true);

        assertThatThrownBy(() -> userService.updateFromApi(form))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Já existe um usuário com este nome de usuário.");

        verify(userRepository, never()).findById(any());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void updateFromApiLancaExcecaoQuandoPerfilForAluno() {
        UserForm form = validForm();
        form.setId(1L);
        form.setRole(UserRole.ALUNO);

        when(userRepository.existsByEmailAndIdNot(form.getEmail(), 1L))
                .thenReturn(false);

        when(userRepository.existsByUsernameAndIdNot(form.getUsername(), 1L))
                .thenReturn(false);

        assertThatThrownBy(() -> userService.updateFromApi(form))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("O perfil deve ser Administrador, Secretário ou Professor.");

        verify(userRepository, never()).findById(any());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void updateFromApiLancaExcecaoQuandoUsuarioNaoExiste() {
        UserForm form = validForm();
        form.setId(99L);

        when(userRepository.existsByEmailAndIdNot(form.getEmail(), 99L))
                .thenReturn(false);

        when(userRepository.existsByUsernameAndIdNot(form.getUsername(), 99L))
                .thenReturn(false);

        when(userRepository.findById(99L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.updateFromApi(form))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("Usuário não encontrado.");

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void deleteRemoveUsuarioQuandoNaoEhOUsuarioLogado() {
        User user = user(
                1L,
                "Ana",
                "ana@email.com",
                "ana"
        );

        when(userRepository.findById(1L))
                .thenReturn(Optional.of(user));

        userService.delete(1L, "outro-usuario");

        verify(userRepository).delete(user);
    }

    @Test
    void deleteLancaExcecaoQuandoUsuarioTentaRemoverPropriaConta() {
        User user = user(
                1L,
                "Ana",
                "ana@email.com",
                "ana"
        );

        when(userRepository.findById(1L))
                .thenReturn(Optional.of(user));

        assertThatThrownBy(() -> userService.delete(1L, "ana"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Você não pode remover seu próprio usuário.");

        verify(userRepository, never()).delete(any(User.class));
    }

    @Test
    void deleteLancaExcecaoQuandoUsuarioNaoExiste() {
        when(userRepository.findById(99L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.delete(99L, "outro"))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("Usuário não encontrado.");

        verify(userRepository, never()).delete(any(User.class));
    }

    private User user(
            Long id,
            String fullName,
            String email,
            String username
    ) {
        User user = new User();

        user.setId(id);
        user.setFullName(fullName);
        user.setEmail(email);
        user.setUsername(username);
        user.setRole(validRole);
        user.setEnabled(true);

        return user;
    }

    private UserForm validForm() {
        UserForm form = new UserForm();

        form.setFullName("Novo Usuário");
        form.setEmail("novo@email.com");
        form.setUsername("novo");
        form.setPassword("senha123");
        form.setRole(validRole);

        return form;
    }

    private UserRole findValidRole() {
        for (UserRole role : UserRole.values()) {
            if (role != UserRole.ALUNO) {
                return role;
            }
        }

        throw new IllegalStateException(
                "UserRole precisa ter pelo menos um perfil diferente de ALUNO."
        );
    }

    private void assertPublicResponse(
            PublicUserResponse response,
            Long id,
            String fullName,
            String email,
            String username
    ) {
        assertThat(response).isNotNull();

        assertThat(readProperty(response, "id")).isEqualTo(id);
        assertThat(readProperty(response, "fullName")).isEqualTo(fullName);
        assertThat(readProperty(response, "email")).isEqualTo(email);
        assertThat(readProperty(response, "username")).isEqualTo(username);
        assertThat(readProperty(response, "role")).isEqualTo(validRole.name());
        assertThat(readProperty(response, "enabled")).isEqualTo(true);
    }

    private Object readProperty(Object target, String propertyName) {
        Class<?> type = target.getClass();

        try {
            Method method;

            try {
                method = type.getMethod(propertyName);
            } catch (NoSuchMethodException exception) {
                String capitalized = Character.toUpperCase(propertyName.charAt(0))
                        + propertyName.substring(1);

                try {
                    method = type.getMethod("get" + capitalized);
                } catch (NoSuchMethodException ignored) {
                    method = type.getMethod("is" + capitalized);
                }
            }

            return method.invoke(target);

        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(
                    "Não foi possível acessar a propriedade '"
                            + propertyName
                            + "' em "
                            + type.getSimpleName(),
                    exception
            );
        }
    }
}
