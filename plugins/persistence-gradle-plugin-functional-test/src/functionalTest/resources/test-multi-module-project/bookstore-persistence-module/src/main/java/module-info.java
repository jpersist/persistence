module com.example.bookstore.persistence {
    requires static java.compiler;
    requires transitive jakarta.persistence;

    // Automatic module name derived from common-persistence-module.jar
    requires com.example.common.persistence;

    exports com.example.bookstore.entity;
}
