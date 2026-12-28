/**
 * Maps rows onto records and beans with Jackson.
 */
module de.chojo.sadu.jackson {
    requires transitive de.chojo.sadu.mapper;
    requires transitive tools.jackson.databind;

    exports de.chojo.sadu.jackson;
}
