using System.Net;
using System.Net.NetworkInformation;
using System.Net.Sockets;
using NAudio.Wave;

namespace CepMikrofon.Alici;

internal sealed class ReceiverForm : Form
{
    private readonly Color green = Color.FromArgb(21,155,97);
    private readonly ComboBox address = new() { DropDownStyle = ComboBoxStyle.DropDownList };
    private readonly ComboBox output = new() { DropDownStyle = ComboBoxStyle.DropDownList };
    private readonly TextBox code = new() { ReadOnly = true };
    private readonly TextBox ip = new() { ReadOnly = true };
    private readonly Label status = new() { Text = "Alıcı kapalı", AutoSize = true };
    private readonly ProgressBar level = new() { Maximum = 100, Height = 12, Dock = DockStyle.Fill };
    private readonly Button toggle = new() { Text = "Alıcıyı başlat" };
    private readonly Button refresh = new() { Text = "Cihazları yenile" };
    private readonly Button copy = new() { Text = "IP ve kodu kopyala", Enabled = false };
    private readonly System.Windows.Forms.Timer timer = new() { Interval = 100 };
    private LanReceiver? receiver;

    private record NetItem(IPAddress Ip, string Name) { public override string ToString() => Ip + "  •  " + Name; }
    private record OutputItem(int Number, string Name) { public override string ToString() => Name; }

    public ReceiverForm()
    {
        Text = "Cep Mikrofon • Windows Alıcı";
        Icon = System.Drawing.Icon.ExtractAssociatedIcon(Application.ExecutablePath);
        MinimumSize = new Size(500, 610); Size = new Size(570, 640);
        StartPosition = FormStartPosition.CenterScreen;
        BackColor = Color.FromArgb(250,252,251); Font = new Font("Segoe UI", 10);
        var content = new TableLayoutPanel { Dock=DockStyle.Fill, Padding=new Padding(22), AutoScroll=true, ColumnCount=1, RowCount=0 };
        Controls.Add(content);
        void Add(Control c, int h)
        {
            int row=content.RowCount++;
            content.RowStyles.Add(new RowStyle(SizeType.Absolute, h));
            c.Dock=DockStyle.Fill; c.Margin=new Padding(0, 3, 0, 3); content.Controls.Add(c,0,row);
        }
        Label LabelOf(string text) => new() { Text=text, TextAlign=ContentAlignment.MiddleLeft, ForeColor=Color.FromArgb(31,46,38) };
        var header=new Label { Text="Cep Mikrofon", TextAlign=ContentAlignment.MiddleCenter, BackColor=Color.FromArgb(20,23,22), ForeColor=Color.White, Font=new Font("Segoe UI",18,FontStyle.Bold) };
        Add(header,56);
        Add(LabelOf("Yerel ağ adresi"),28); Add(address,36);
        Add(LabelOf("Ses çıkışı • konferans için CABLE Input seçin"),28); Add(output,36);
        Add(refresh,36);
        Add(LabelOf("Telefonda girilecek IP adresi"),27); Add(ip,34);
        Add(LabelOf("Alıcı kodu (her başlangıçta yenilenir)"),27); Add(code,34);
        Add(copy,36);
        toggle.BackColor=green; toggle.ForeColor=Color.White; toggle.FlatStyle=FlatStyle.Flat;
        toggle.FlatAppearance.BorderSize=0; Add(toggle,46);
        status.ForeColor=green; status.TextAlign=ContentAlignment.MiddleCenter; Add(status,32); Add(level,22);
        var info=new Label { Text="Teams, Zoom, Meet ve diğer uygulamalarda mikrofon olarak CABLE Output seçin. VB-CABLE sürücüsü ayrı kurulmalıdır.", ForeColor=Color.FromArgb(74,82,77), AutoSize=false };
        Add(info,53);
        var link = new LinkLabel { Text="VB-CABLE resmi indirme sayfası", TextAlign=ContentAlignment.MiddleCenter };
        link.LinkClicked += (_,_) => System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo("https://vb-audio.com/Cable/"){UseShellExecute=true});
        Add(link,30);
        Add(new Label { Text="Muhammed Yusuf OLGUN", ForeColor=Color.FromArgb(165,174,168), TextAlign=ContentAlignment.MiddleCenter },30);

        refresh.Click += (_,_) => LoadDevices();
        toggle.Click += (_,_) => ToggleReceiver();
        copy.Click += (_,_) => {
            if (receiver == null) return;
            try { Clipboard.SetText("IP: "+ip.Text+"\r\nAlıcı kodu: "+code.Text); status.Text="Alıcı bilgileri kopyalandı"; }
            catch (Exception ex) { MessageBox.Show(ex.Message, "Kopyalama hatası"); }
        };
        timer.Tick += (_,_) => {
            if (receiver == null) return;
            status.Text=receiver.Status; level.Value=Math.Clamp(receiver.Level,0,100);
            if (!receiver.IsRunning) StopReceiver(receiver.Status);
        };
        FormClosing += (_,_) => { timer.Stop(); StopReceiver("Alıcı kapalı"); };
        LoadDevices(); timer.Start();
    }

    private void LoadDevices()
    {
        address.Items.Clear(); output.Items.Clear();
        foreach (var nic in NetworkInterface.GetAllNetworkInterfaces())
        {
            if (nic.OperationalStatus != OperationalStatus.Up ||
                nic.NetworkInterfaceType is NetworkInterfaceType.Loopback or NetworkInterfaceType.Tunnel) continue;
            foreach (var a in nic.GetIPProperties().UnicastAddresses)
            {
                if (a.Address.AddressFamily != AddressFamily.InterNetwork) continue;
                byte[] b = a.Address.GetAddressBytes();
                // Match the Android sender's private LAN IPv4 validation.
                if (b[0] != 10 && !(b[0]==172 && b[1]>=16 && b[1]<=31) && !(b[0]==192 && b[1]==168)) continue;
                address.Items.Add(new NetItem(a.Address,nic.Name));
            }
        }
        if (address.Items.Count>0) address.SelectedIndex=0;
        int cable=-1;
        for (int i=0;i<WaveOut.DeviceCount;i++)
        {
            string name=WaveOut.GetCapabilities(i).ProductName;
            output.Items.Add(new OutputItem(i,name));
            if (cable < 0 && name.Contains("CABLE Input",StringComparison.OrdinalIgnoreCase)) cable=i;
        }
        if (cable>=0) output.SelectedIndex=cable;
        status.Text = cable>=0 ? "Sanal ses çıkışı bulundu" : "Konferans için sanal ses çıkışını kurun ve seçin";
    }
    private void ToggleReceiver()
    {
        if (receiver!=null) { StopReceiver("Alıcı kapalı"); return; }
        if (address.SelectedItem is not NetItem net || output.SelectedItem is not OutputItem device)
        {
            MessageBox.Show("Yerel ağ adresini ve ses çıkışını seçin.","Cep Mikrofon"); return;
        }
        if (!device.Name.Contains("CABLE",StringComparison.OrdinalIgnoreCase) &&
            !device.Name.Contains("Voicemeeter",StringComparison.OrdinalIgnoreCase))
        {
            var answer=MessageBox.Show("Bu seçim fiziksel hoparlör olabilir; mikrofon olarak kullanılabilmesi için sanal kablonun girişini seçmeniz gerekir. Yine de bu çıkışı kullanılsın mı?",
                "Ses çıkışını doğrula",MessageBoxButtons.YesNo,MessageBoxIcon.Information);
            if (answer!=DialogResult.Yes) return;
        }
        try
        {
            receiver=new LanReceiver(net.Ip,device.Number);
            ip.Text=net.Ip.ToString(); code.Text=receiver.Code;
            toggle.Text="Alıcıyı durdur"; address.Enabled=output.Enabled=refresh.Enabled=false; copy.Enabled=true;
        }
        catch (Exception ex) { MessageBox.Show("Alıcı açılamadı: "+ex.Message,"Cep Mikrofon"); }
    }
    private void StopReceiver(string text)
    {
        receiver?.Dispose(); receiver=null;
        code.Clear(); ip.Clear(); level.Value=0; status.Text=text;
        toggle.Text="Alıcıyı başlat"; address.Enabled=output.Enabled=refresh.Enabled=true; copy.Enabled=false;
    }
}
