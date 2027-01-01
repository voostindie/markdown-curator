package nl.ulso.curator.addon.markergraph;

/// An undirected edge between two different documents, by name; `first` always sorts before
/// `second`, so that there is exactly one way to represent an edge.
record Edge(String first, String second)
{
    Edge
    {
        if (first.compareTo(second) >= 0)
        {
            throw new IllegalArgumentException("Use 'edgeBetween' to create edges.");
        }
    }

    static Edge edgeBetween(String name, String otherName)
    {
        return name.compareTo(otherName) < 0
               ? new Edge(name, otherName)
               : new Edge(otherName, name);
    }
}
