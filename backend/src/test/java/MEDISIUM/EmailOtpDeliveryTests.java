package MEDISIUM;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.Properties;

import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

class EmailOtpDeliveryTests {
    @Test
    void sendsRegistrationOtpDirectlyToAnUnregisteredEmailAddress() throws Exception {
        ApplicationUserRepository users = mock(ApplicationUserRepository.class);
        JavaMailSender sender = mock(JavaMailSender.class);
        MimeMessage mimeMessage = new MimeMessage(Session.getInstance(new Properties()));
        when(sender.createMimeMessage()).thenReturn(mimeMessage);
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("mailSender", sender);

        DevelopmentOtpDelivery delivery = new DevelopmentOtpDelivery(false, "default", true,
                "no-reply@medisium.test", users, beans.getBeanProvider(JavaMailSender.class), mock(BrevoOtpDelivery.class));
        ReflectionTestUtils.setField(delivery, "smtpHost", "mail.dev.local");
        ReflectionTestUtils.setField(delivery, "smtpUsername", "unit-test-user");
        ReflectionTestUtils.setField(delivery, "smtpPassword", "UnitTestPassword123");

        delivery.deliverToEmailAddress("new-patient@medisium.test", "012345");
        mimeMessage.saveChanges();

        verify(sender).send(mimeMessage);
        verify(users, never()).findByUsernameIgnoreCase("new-patient@medisium.test");
        assertEquals("new-patient@medisium.test",
                ((InternetAddress) mimeMessage.getRecipients(MimeMessage.RecipientType.TO)[0]).getAddress());
        assertTrue(readText(mimeMessage).contains("012345"));
    }

    @Test
    void sendsGenericOtpEmailToPersistentAccountWithTextAndHtmlAlternatives() throws Exception {
        ApplicationUserRepository users = mock(ApplicationUserRepository.class);
        when(users.findByUsernameIgnoreCase("doctor"))
                .thenReturn(Optional.of(new ApplicationUser("doctor", "doctor@medisium.test", "hash", UserRole.DOCTOR)));
        JavaMailSender sender = mock(JavaMailSender.class);
        MimeMessage mimeMessage = new MimeMessage(Session.getInstance(new Properties()));
        when(sender.createMimeMessage()).thenReturn(mimeMessage);
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("mailSender", sender);

        DevelopmentOtpDelivery delivery = new DevelopmentOtpDelivery(false, "default", true,
                "no-reply@medisium.test", users, beans.getBeanProvider(JavaMailSender.class), mock(BrevoOtpDelivery.class));
        ReflectionTestUtils.setField(delivery, "smtpHost", "mail.dev.local");
        ReflectionTestUtils.setField(delivery, "smtpUsername", "unit-test-user");
        ReflectionTestUtils.setField(delivery, "smtpPassword", "UnitTestPassword123");
        delivery.deliver("doctor", "012345");
        mimeMessage.saveChanges();

        verify(sender).send(mimeMessage);
        assertEquals("MediSium verification code", mimeMessage.getSubject());
        assertEquals("no-reply@medisium.test", ((InternetAddress) mimeMessage.getFrom()[0]).getAddress());
        assertEquals("doctor@medisium.test", ((InternetAddress) mimeMessage.getRecipients(MimeMessage.RecipientType.TO)[0]).getAddress());
        String body = readText(mimeMessage);
        assertTrue(body.contains("012345"));
        assertTrue(body.contains("sign-in, registration, or password recovery"));
        assertTrue(body.contains("expires in 5 minutes"));
        assertFalse(body.contains("Password Reset Verification Code"));
        assertFalse(delivery.isConsoleEnabled(), "Email delivery must not advertise local console codes");
    }

    @Test
    void productionProfileRejectsMissingSmtpConfigurationWithoutExposingCredentialValues() {
        ApplicationUserRepository users = mock(ApplicationUserRepository.class);
        JavaMailSender sender = mock(JavaMailSender.class);
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("mailSender", sender);
        DevelopmentOtpDelivery delivery = new DevelopmentOtpDelivery(false, "prod", true,
                "no-reply@example.invalid", users, beans.getBeanProvider(JavaMailSender.class), mock(BrevoOtpDelivery.class));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                delivery::validateProductionConfiguration);

        assertTrue(error.getMessage().contains("MEDISIUM_MAIL_HOST"));
        assertFalse(delivery.isConsoleEnabled());
    }

    @Test
    void productionProfileRejectsReservedTestSenderDomain() {
        ApplicationUserRepository users = mock(ApplicationUserRepository.class);
        JavaMailSender sender = mock(JavaMailSender.class);
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("mailSender", sender);
        DevelopmentOtpDelivery delivery = new DevelopmentOtpDelivery(false, "prod", true,
                "no-reply@medisium.test", users, beans.getBeanProvider(JavaMailSender.class), mock(BrevoOtpDelivery.class));
        ReflectionTestUtils.setField(delivery, "smtpHost", "mail.dev.local");
        ReflectionTestUtils.setField(delivery, "smtpUsername", "unit-test-user");
        ReflectionTestUtils.setField(delivery, "smtpPassword", "UnitTestPassword123");

        IllegalStateException error = assertThrows(IllegalStateException.class,
                delivery::validateProductionConfiguration);

        assertTrue(error.getMessage().contains("MEDISIUM_OTP_FROM"));
        assertFalse(delivery.isConsoleEnabled());
    }

    private String readText(Part part) throws Exception {
        Object content = part.getContent();
        if (content instanceof String text) return text;
        if (content instanceof Multipart multipart) {
            StringBuilder result = new StringBuilder();
            for (int index = 0; index < multipart.getCount(); index++) {
                result.append(readText(multipart.getBodyPart(index)));
            }
            return result.toString();
        }
        return "";
    }
}
