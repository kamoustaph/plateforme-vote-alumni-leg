package sn.alumnileg.vote.web.admin;

import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.*;

import sn.alumnileg.vote.domain.AdminUser;
import sn.alumnileg.vote.security.CurrentUser;
import sn.alumnileg.vote.service.AdminUserService;

@RestController
@RequestMapping("/api/admin")
public class AdminAuthController {

    public record LoginRequest(String username, String password) { }

    public record AdminView(Long id, String username, String fullName, boolean active, boolean locked) {
        static AdminView of(AdminUser a) {
            return new AdminView(a.getId(), a.getUsername(), a.getFullName(), a.isActive(), a.getLockedUntil() != null
                    && a.getLockedUntil().isAfter(java.time.Instant.now()));
        }
    }

    public record CreateAdmin(String username, String fullName, String password) { }

    public record PasswordChange(String currentPassword, String newPassword) { }

    public record PasswordReset(String newPassword) { }

    public record ActiveChange(boolean active) { }

    private final AdminUserService admins;

    public AdminAuthController(AdminUserService admins) {
        this.admins = admins;
    }

    @PostMapping("/auth/login")
    public AdminUserService.LoginResult login(@RequestBody LoginRequest req) {
        return admins.login(req.username(), req.password());
    }

    @GetMapping("/me")
    public AdminView me() {
        return AdminView.of(admins.get(CurrentUser.adminUsername()));
    }

    @PostMapping("/me/password")
    public Map<String, String> changePassword(@RequestBody PasswordChange req) {
        admins.changeOwnPassword(CurrentUser.adminUsername(), req.currentPassword(), req.newPassword());
        return Map.of("message", "Mot de passe modifié.");
    }

    @GetMapping("/accounts")
    public List<AdminView> accounts() {
        return admins.list().stream().map(AdminView::of).toList();
    }

    @PostMapping("/accounts")
    public AdminView create(@RequestBody CreateAdmin req) {
        return AdminView.of(admins.create(req.username(), req.fullName(), req.password(), CurrentUser.adminUsername()));
    }

    @PutMapping("/accounts/{id}/active")
    public AdminView setActive(@PathVariable Long id, @RequestBody ActiveChange req) {
        return AdminView.of(admins.setActive(id, req.active(), CurrentUser.adminUsername()));
    }

    @PutMapping("/accounts/{id}/password")
    public Map<String, String> resetPassword(@PathVariable Long id, @RequestBody PasswordReset req) {
        admins.resetPassword(id, req.newPassword(), CurrentUser.adminUsername());
        return Map.of("message", "Mot de passe réinitialisé.");
    }
}
