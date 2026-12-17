# Black HUAWEI FreeBuds 6i artwork

The project owner confirmed permission to include the official Huawei black FreeBuds 6i artwork. Huawei retains ownership of its source images; they are not relicensed by the GPL code license. LibreBuds+ is independent and is not endorsed by Huawei.

- [Individual earbuds (L/R)](https://img01.huaweifile.com/eu/uk/huawei/uomcdn/GBHW/pms/202405/gbom/6942103123542/group/800_800_D312C89CC440F13D741587284E96399E.png)
- [Closed case](https://img01.huaweifile.com/eu/uk/huawei/uomcdn/GBHW/pms/202405/gbom/6942103123542/group/800_800_B6B77D99DBFE0DD39E651C5962EE4BE0.png)
- [Open case](https://img01.huaweifile.com/sg/ms/ph/pms/uomcdn/PH_HW_B2B2C/pms/202407/gbom/6942103123542/800_800_020B865C0EC8AD5F601C67FA5A34446Bmp.png)

The import script splits the L/R image, crops transparent margins, normalizes image sizes and writes five local PNGs in drawable-nodpi. The signed preview workflow imports them once, commits the PNGs and source hash manifest, and refuses to publish if the import fails. There is no runtime image download. The artwork is independent of the app's accent setting; other models retain their original assets.
