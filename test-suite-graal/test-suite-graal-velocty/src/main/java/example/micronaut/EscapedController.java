package example.micronaut;

import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.views.ModelAndView;

@Controller("/escaped")
public class EscapedController {

    @Get
    public ModelAndView<User> escaped() {
        return new ModelAndView<>("template/home", new User("<b>test-user</b>", true));
    }
}
