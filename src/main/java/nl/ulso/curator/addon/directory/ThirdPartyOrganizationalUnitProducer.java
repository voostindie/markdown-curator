package nl.ulso.curator.addon.directory;

import jakarta.inject.Inject;
import nl.ulso.curator.extension.ExtensionScope;
import nl.ulso.curator.vault.Document;

@ExtensionScope
final class ThirdPartyOrganizationalUnitProducer
    extends OrganizationalUnitProcessor<ThirdParty>
{
    @Inject
    ThirdPartyOrganizationalUnitProducer(DirectorySettings settings)
    {
        super(settings);
    }

    @Override
    protected Class<ThirdParty> entityClass()
    {
        return ThirdParty.class;
    }

    @Override
    protected Document resolveDocumentFrom(ThirdParty thirdParty)
    {
        return thirdParty.document();
    }
}
