module com.example.bookstore.service {
    requires static java.compiler;
    requires transitive jakarta.persistence;
    requires jakarta.cdi;
    requires jakarta.transaction;

    // Automatic module from common-persistence-module (via jarFile -> api)
    requires com.example.common.persistence;
    requires com.example.bookstore.persistence;

    // Required because static weaving injects EclipseLink types into your entities
    requires org.eclipse.persistence.core;

    exports com.example.bookstore.model;
    exports com.example.bookstore.service;

    // Allows EclipseLink to reflectively access private entity fields
    opens com.example.bookstore.model to org.eclipse.persistence.core, org.eclipse.persistence.jpa;
}
