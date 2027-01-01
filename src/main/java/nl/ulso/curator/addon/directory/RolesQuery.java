package nl.ulso.curator.addon.directory;

import jakarta.inject.Inject;
import nl.ulso.curator.change.Changelog;
import nl.ulso.curator.query.*;

import java.util.*;

import static java.util.Comparator.comparing;
import static nl.ulso.curator.query.QueryResult.table;

class RolesQuery
    implements Query
{
    private final Directory directory;
    private final DirectoryMessages messages;

    @Inject
    public RolesQuery(Directory directory, DirectoryMessages messages)
    {
        this.directory = directory;
        this.messages = messages;
    }

    @Override
    public String name()
    {
        return "roles";
    }

    @Override
    public String description()
    {
        return "lists all roles of a contact across all organizational units";
    }

    @Override
    public Map<String, String> supportedConfiguration()
    {
        return Map.of("contact", "Name of the contact; defaults to the current document");
    }

    @Override
    public boolean isImpactedBy(Changelog changelog, QueryDefinition definition)
    {
        return resolveContact(definition).map(contact ->
            changelog.changesFor(Role.class).anyMatch(change ->
                change.value().contactName().contentEquals(contact.name())
            )
        ).orElse(false);
    }

    @Override
    public QueryResult run(QueryDefinition definition)
    {
        return resolveContact(definition).map(contact ->
        {
            var unitColumn = messages.organizationalUnit();
            var roleColumn = messages.role();
            var roles = directory.allRolesFor(contact)
                .sorted(comparing(role -> role.organizationalUnit().document().sortableTitle()))
                .map(role -> Map.of(
                    unitColumn, role.organizationalUnit().document().link(),
                    roleColumn, role.description()
                ))
                .toList();
            return table(List.of(unitColumn, roleColumn), roles);

        }).orElseGet(() ->
            QueryResult.error("Not a valid contact configured.")
        );
    }

    private Optional<Contact> resolveContact(QueryDefinition definition)
    {
        var contactName = definition.configuration()
            .string("contact", definition.document().name());
        return directory.contactNamed(contactName);
    }
}
