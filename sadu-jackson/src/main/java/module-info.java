/**
 * Maps rows onto records and beans with Jackson.
 */
module de.chojo.sadu.jackson {
    requires transitive de.chojo.sadu.mapper;
    requires transitive de.chojo.sadu.queries;
    requires transitive tools.jackson.databind;

    exports de.chojo.sadu.jackson;
}
