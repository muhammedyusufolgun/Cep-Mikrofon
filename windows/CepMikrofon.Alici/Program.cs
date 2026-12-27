namespace CepMikrofon.Alici;
internal static class Program
{
    [STAThread]
    public static int Main(string[] args)
    {
        if (args.Contains("--self-test")) return WireProtocol.SelfTest() ? 0 : 1;
        ApplicationConfiguration.Initialize();
        Application.Run(new ReceiverForm());
        return 0;
    }
}
