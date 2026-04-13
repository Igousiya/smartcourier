package org.sc.common.it;

import org.sc.common.error.ServiceException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class BoomMvcController {
    @GetMapping("/boom")
    public void boom() {
        throw new ServiceException("bad", HttpStatus.CONFLICT, "E_TEST");
    }
}
