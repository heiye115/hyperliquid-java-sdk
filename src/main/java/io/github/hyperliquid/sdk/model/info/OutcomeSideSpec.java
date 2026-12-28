package io.github.hyperliquid.sdk.model.info;

/**
 * One side of an outcome market (e.g. "Yes"/"No").
 */
public class OutcomeSideSpec {

    private String name;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    @Override
    public String toString() {
        return "OutcomeSideSpec{name='" + name + "'}";
    }
}
