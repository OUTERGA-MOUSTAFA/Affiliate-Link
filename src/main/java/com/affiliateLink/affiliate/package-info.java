@ApplicationModule(allowedDependencies = { "common", "profile", "offer" })
//allowedDependencies فيها لائحة ديال الأسماء ديال المودولات اللي مسموح لهاد المودول يستعمل الـ API ديالهم.
package com.affiliateLink.affiliate;
//اش تزيد annotations على الـ package كاملة
import org.springframework.modulith.ApplicationModule;