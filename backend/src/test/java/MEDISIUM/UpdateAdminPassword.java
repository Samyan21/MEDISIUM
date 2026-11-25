package MEDISIUM;

import java.sql.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

public class UpdateAdminPassword {
    public static void main(String[] args) throws Exception {
        String url = "jdbc:postgresql://127.0.0.1:55435/medisium";
        String user = "postgres";
        String password = "Samyan21";
        
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        String encodedPassword = encoder.encode("MediSiumLocalAdmin2026!");
        
        System.out.println("Encoded password: " + encodedPassword);
        
        try (Connection conn = DriverManager.getConnection(url, user, password)) {
            // Update admin user password
            String sql = "UPDATE application_users SET password_hash = ? WHERE username = 'admin'";
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setString(1, encodedPassword);
                int rows = stmt.executeUpdate();
                System.out.println("Updated " + rows + " row(s)");
            }
        }
    }
}
