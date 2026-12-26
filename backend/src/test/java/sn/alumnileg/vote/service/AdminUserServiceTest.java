package sn.alumnileg.vote.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class AdminUserServiceTest {

    @Test
    void motDePasseRobuste() {
        assertThatCode(() -> AdminUserService.validatePassword("Comite2026vote")).doesNotThrowAnyException();
        assertThatThrownBy(() -> AdminUserService.validatePassword("court1")).hasMessageContaining("au moins");
        assertThatThrownBy(() -> AdminUserService.validatePassword("seulementdeslettres")).hasMessageContaining("lettres et des chiffres");
        assertThatThrownBy(() -> AdminUserService.validatePassword("1234567890123")).hasMessageContaining("lettres et des chiffres");
        assertThatThrownBy(() -> AdminUserService.validatePassword("éééééééééé1")).hasMessageContaining("lettres et des chiffres");
        assertThatThrownBy(() -> AdminUserService.validatePassword("a1".repeat(40))).hasMessageContaining("72");
        assertThatThrownBy(() -> AdminUserService.validatePassword(null)).isInstanceOf(ApiException.class);
    }
}
