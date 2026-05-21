package com.victor;

import clojure.java.api.Clojure;
import clojure.lang.IFn;

public class ClojureBridge {

    static {
        IFn require = Clojure.var("clojure.core", "require");
        require.invoke(
                Clojure.read("com.victor.knn-taxi")
        );
    }

    public static Object executar() {
        IFn fn = Clojure.var(
                "com.victor.knn-taxi",
                "executar"
        );
        return fn.invoke();
    }
}