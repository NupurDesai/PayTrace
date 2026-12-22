package com.paytrace;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Lets the React routes survive a page refresh when one image serves everything. */
@Controller
public class SpaController {
    @GetMapping({"/transactions/**", "/reconciliation/**", "/exceptions", "/settlements",
            "/reports", "/audit", "/users"})
    String index() {
        return "forward:/index.html";
    }
}
