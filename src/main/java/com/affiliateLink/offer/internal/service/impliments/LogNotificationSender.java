package com.affiliateLink.offer.internal.service.impliments;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.affiliateLink.offer.internal.service.NotificationSender;

@Service 
public class LogNotificationSender implements NotificationSender {

    private static final Logger log = LoggerFactory.getLogger(LogNotificationSender.class);

        @Override
    public void send(List<String> recipients, String subject, String message) {
        // INFO : seulement le nombre (pas d'adresse, pas de nom d'entreprise dans le sujet)
        // log.info("Notification sent to {} publisher(s)", recipients.size());
        log.atInfo()
                .setMessage("Notification sent to {} publisher(s)")
                .addArgument(recipients.size())
                .addKeyValue("event", "notification.envoyee")
                .addKeyValue("destinataires", recipients.size())
                .log();
        // DEBUG (dev uniquement) : contenu complet
        // log.debug("Notification subject: {} / body: {}", subject, message);
        log.atDebug()
                .setMessage("Notification subject: {} / body: {}")
                .addArgument(subject)
                .addArgument(message)
                .addKeyValue("event", "notification.contenu")
                .log();
    }
}
