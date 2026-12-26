# راهنمای نصب و اجرای روزانه اسکرپر ویندوز (ایران آنتیک)

این بسته به‌صورت مستقل روی کامپیوتر ویندوز شما اجرا می‌شود و هیچ نیازی به سرور دائمی ندارد.
فقط سکه‌ها و اسکناس‌های سایت `iranantiq.com` بررسی می‌شوند و فایل `catalog.json` به همراه تاریخچه قیمت و گزارش خطا (`scraper.log`) ذخیره می‌شود.

## ۱) پیش‌نیاز
1. پایتون **۳.۱۰ یا بالاتر** را از [python.org](https://www.python.org/downloads/windows/) نصب کنید.
2. در صفحه اول نصب پایتون، حتماً گزینه **Add Python to PATH** را تیک بزنید.

## ۲) آماده‌سازی پوشه
همه فایل‌های این بسته را در مسیر زیر کپی کنید:
```
C:\IranAntiqueScraper\
  ├── scraper.py
  ├── requirements.txt
  ├── run_daily.bat
  ├── run_daily.ps1
  └── task_scheduler.xml
```

## ۳) راه‌اندازی محیط مجازی (venv) و اجرای اول
ساده‌ترین روش: روی **`run_daily.bat`** دو بار کلیک کنید! محیط مجازی `.venv` خودکار ساخته می‌شود و کتابخانه‌ها نصب می‌شوند.

یا دستی در Command Prompt / PowerShell:
```powershell
cd C:\IranAntiqueScraper
python -m venv .venv
.\.venv\Scripts\activate
pip install -r requirements.txt
python scraper.py --output catalog.json --log scraper.log
```

### فعال‌سازی اختیاری Playwright (اگر سایت صفحه را مسدود کرد)
```powershell
.\.venv\Scripts\activate
pip install playwright
playwright install chromium
python scraper.py --use-playwright --output catalog.json --log scraper.log
```

## ۴) اجرای خودکار روزانه با Windows Task Scheduler
### روش اول (فایل XML آماده):
1. کلید Windows را بزنید و **Task Scheduler** را باز کنید.
2. از منوی سمت راست گزینه **Import Task...** را بزنید.
3. فایل `C:\IranAntiqueScraper\task_scheduler.xml` را انتخاب و **OK** کنید.
4. اگر پوشه شما مسیر دیگری است، در تب Actions مسیر `run_daily.bat` را اصلاح کنید.

### روش دوم (دستور سریع PowerShell / CMD):
```cmd
schtasks /Create /TN "IranAntiqueDailyPriceSync" /XML "C:\IranAntiqueScraper\task_scheduler.xml" /F
```

## ۵) انتقال فایل `catalog.json` به اپلیکیشن موبایل
1. فایل `catalog.json` تولید‌شده در پوشه را از طریق کابل، ایمیل، Google Drive یا پیام‌رسان به گوشی بفرستید.
2. در اپلیکیشن **گنجینه سکه**، به صفحه **پشتیبان و ابزار** (یا دکمه در صفحه خانه) بروید.
3. روی **بارگذاری فایل catalog.json** بزنید و فایل را انتخاب کنید.
4. اگر موردی در سایت حذف یا تغییر نام داده باشد، موجودی و یادداشت شما **هرگز حذف نمی‌شود** و با برچسب **«ناموجود / نیازمند بررسی»** و حفظ آخرین قیمت معتبر نمایش داده می‌شود.
