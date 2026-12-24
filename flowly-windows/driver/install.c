// Dedicated x64 installer. Only the pinned, embedded MttVDD package can be installed.
// The OS verifies the driver catalog. Never import certificates or change signing policy.
#define _WIN32_WINNT 0x0A00
#define UNICODE
#define _UNICODE
#include <windows.h>
#include <setupapi.h>
#include <newdev.h>
#include <sddl.h>
#include <objbase.h>
#include <wchar.h>
#include <strsafe.h>

static const GUID display={0x4d36e968,0xe325,0x11ce,{0xbf,0xc1,0x08,0x00,0x2b,0xe1,0x03,0x18}};
static const WCHAR hw[]=L"Root\\MttVDD\0";
static const WCHAR *names[]={L"MttVDD.inf",L"MttVDD.dll",L"MttVDD.cat"};
static const WCHAR settings[]=L"C:\\VirtualDisplayDriver\\vdd_settings.xml";

static int unpack(int id,const WCHAR *file){
    HRSRC res=FindResourceW(NULL,MAKEINTRESOURCEW(id),RT_RCDATA);
    if(!res)return 0;
    DWORD size=SizeofResource(NULL,res),written=0;
    void *bytes=LockResource(LoadResource(NULL,res));
    if(!bytes||!size)return 0;
    HANDLE out=CreateFileW(file,GENERIC_WRITE,0,NULL,CREATE_NEW,FILE_ATTRIBUTE_NORMAL,NULL);
    if(out==INVALID_HANDLE_VALUE)return 0;
    int ok=WriteFile(out,bytes,size,&written,NULL)&&written==size;
    CloseHandle(out);
    if(!ok)DeleteFileW(file);
    return ok;
}
static int prepareConfig(void){
    // Leave pre-existing settings and junctions untouched. Never write into a pre-existing directory.
    PSECURITY_DESCRIPTOR sd=NULL;
    if(!ConvertStringSecurityDescriptorToSecurityDescriptorW(
          L"D:P(A;OICI;FA;;;BA)(A;OICI;FA;;;SY)(A;OICI;GRGX;;;AU)",SDDL_REVISION_1,&sd,NULL))return 0;
    SECURITY_ATTRIBUTES sa={sizeof(sa),sd,FALSE};
    BOOL created=CreateDirectoryW(L"C:\\VirtualDisplayDriver",&sa);
    DWORD code=GetLastError();
    LocalFree(sd);
    if(created)return unpack(104,settings);
    DWORD attr=GetFileAttributesW(L"C:\\VirtualDisplayDriver");
    return code==ERROR_ALREADY_EXISTS&&attr!=INVALID_FILE_ATTRIBUTES&&
        (attr&FILE_ATTRIBUTE_DIRECTORY)&&!(attr&FILE_ATTRIBUTE_REPARSE_POINT);
}
static int install(const WCHAR *inf){
    HDEVINFO devices=SetupDiGetClassDevsW(&display,NULL,NULL,0);
    if(devices==INVALID_HANDLE_VALUE)return 12;
    int result=13,found=0,created=0;
    SP_DEVINFO_DATA info={0};info.cbSize=sizeof(info);
    for(DWORD i=0;;i++){
        if(!SetupDiEnumDeviceInfo(devices,i,&info)){
            if(GetLastError()!=ERROR_NO_MORE_ITEMS)goto done;
            break;
        }
        WCHAR ids[4098]={0};
        if(!SetupDiGetDeviceRegistryPropertyW(devices,&info,SPDRP_HARDWAREID,NULL,(PBYTE)ids,4096*sizeof(WCHAR),NULL))continue;
        for(WCHAR *id=ids;*id;id+=wcslen(id)+1){
            if(!_wcsicmp(id,hw)||!_wcsicmp(id,L"MttVDD")){found=1;break;}
        }
        if(found)break;
    }
    if(!found){
        if(!SetupDiCreateDeviceInfoW(devices,L"Display",&display,NULL,NULL,DICD_GENERATE_ID,&info))goto done;
        if(!SetupDiSetDeviceRegistryPropertyW(devices,&info,SPDRP_HARDWAREID,(PBYTE)hw,sizeof(hw)))goto done;
        if(!SetupDiCallClassInstaller(DIF_REGISTERDEVICE,devices,&info))goto done;
        created=1;
    }
    BOOL reboot=FALSE;
    if(UpdateDriverForPlugAndPlayDevicesW(NULL,hw,inf,0,&reboot)){
        result=reboot?2:0;
    }else{
        DWORD e=GetLastError();
        if(created)SetupDiCallClassInstaller(DIF_REMOVE,devices,&info);
        result=(!created&&e==ERROR_NO_MORE_ITEMS)?3:14;
    }
done:
    SetupDiDestroyDeviceInfoList(devices);
    return result;
}
int WINAPI wWinMain(HINSTANCE h,HINSTANCE prev,LPWSTR args,int show){
    SetDefaultDllDirectories(LOAD_LIBRARY_SEARCH_SYSTEM32);
    HANDLE lock=CreateMutexW(NULL,FALSE,L"Local\\FlowlyVddInstaller");
    if(!lock||GetLastError()==ERROR_ALREADY_EXISTS)return 10;
    WCHAR win[MAX_PATH],dir[MAX_PATH],guid[48],path[3][MAX_PATH];
    GUID id;
    if(FAILED(CoCreateGuid(&id))||!StringFromGUID2(&id,guid,48))return 11;
    UINT n=GetWindowsDirectoryW(win,MAX_PATH);
    if(!n||n>=MAX_PATH||FAILED(StringCchPrintfW(dir,MAX_PATH,L"%ls\\flowly-%ls",win,guid)))return 11;
    if(!CreateDirectoryW(dir,NULL))return 11;
    int count=0,result=11;
    for(;count<3;count++){
        if(FAILED(StringCchPrintfW(path[count],MAX_PATH,L"%ls\\%ls",dir,names[count])))goto cleanup;
        if(!unpack(101+count,path[count]))goto cleanup;
    }
    if(prepareConfig())result=install(path[0]);
cleanup:
    while(count>0)DeleteFileW(path[--count]);
    RemoveDirectoryW(dir);CloseHandle(lock);
    return result;
}
