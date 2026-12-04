package com.affiliateLink;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableAsync // enable @Async on any method work
@EnableScheduling//"تنفيذ المهام أوتوماتيكياً فوقت محدد" enable any method use @Schaduling to delete Refresh Tokens اللي ماتو in database
public class AffiliateLinkApplication {

    public static void main(String[] args) {
        SpringApplication.run(AffiliateLinkApplication.class, args);
    }

}