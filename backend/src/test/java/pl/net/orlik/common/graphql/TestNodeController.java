package pl.net.orlik.common.graphql;

import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

/** Test only ({@code graphql/test-limits.graphqls}): nodes nested as deep as the query asks. */
@Controller
class TestNodeController {

    record TestNode(int level) {
    }

    @QueryMapping
    TestNode testNode() {
        return new TestNode(1);
    }

    @SchemaMapping
    TestNode child(TestNode parent) {
        return new TestNode(parent.level() + 1);
    }
}
