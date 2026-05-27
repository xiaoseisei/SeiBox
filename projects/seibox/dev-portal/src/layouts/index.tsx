import { useEffect, useState } from 'react';
import { Outlet, useLocation, useNavigate } from 'umi';
import { ProLayout, PageLoading } from '@ant-design/pro-components';
import { ConfigProvider, Dropdown, Avatar, Space, Typography } from 'antd';
import {
  AppstoreOutlined,
  CloudUploadOutlined,
  DashboardOutlined,
  LogoutOutlined,
  SafetyOutlined,
  SettingOutlined,
  UserOutlined,
} from '@ant-design/icons';
import {
  authFetch,
  isAuthenticated,
  refreshAccessToken,
  logout as apiLogout,
  getCurrentNickname,
} from '@/services/auth';

const { Text } = Typography;

interface UserProfile {
  role: string;
}

export default function BasicLayout() {
  const location = useLocation();
  const navigate = useNavigate();
  const [authChecked, setAuthChecked] = useState(false);
  const [role, setRole] = useState<string | null>(null);

  useEffect(() => {
    (async () => {
      if (!isAuthenticated()) {
        const ok = await refreshAccessToken();
        if (!ok) {
          navigate(`/login?redirect=${encodeURIComponent(location.pathname)}`, {
            replace: true,
          });
          return;
        }
      }

      try {
        const profile = (await authFetch('/api/auth/me')) as UserProfile;
        setRole(profile.role || null);
      } catch {
        setRole(null);
      } finally {
        setAuthChecked(true);
      }
    })();
  }, []);

  if (!authChecked) {
    return <PageLoading />;
  }

  const nickname = getCurrentNickname() || '开发者';
  const menuRoutes = [
    {
      path: '/release-studio',
      name: '智能上传发布台',
      icon: <CloudUploadOutlined />,
    },
    {
      path: '/games',
      name: '我的游戏',
      icon: <AppstoreOutlined />,
    },
    {
      path: '/dashboard',
      name: '工作台',
      icon: <DashboardOutlined />,
    },
    ...(role === 'admin'
      ? [
          {
            path: '/review-queue',
            name: '审核队列',
            icon: <SafetyOutlined />,
          },
        ]
      : []),
    {
      path: '/profile',
      name: '我的',
      icon: <UserOutlined />,
    },
  ];

  const handleLogout = async () => {
    await apiLogout();
    navigate('/login', { replace: true });
  };

  return (
    <ConfigProvider
      theme={{
        token: {
          borderRadius: 16,
          borderRadiusLG: 20,
          colorPrimary: '#1677ff',
          fontFamily: '"Segoe UI","PingFang SC","Microsoft YaHei",sans-serif',
        },
        components: {
          Layout: {
            headerBg: 'rgba(255,255,255,0.84)',
          },
          Card: { borderRadiusLG: 16 },
          Table: { borderRadiusLG: 16 },
        },
      }}
    >
      <ProLayout
        title="SeiBox 开发者门户"
        logo={null}
        layout="side"
        navTheme="light"
        fixedHeader
        fixSiderbar
        route={{ routes: menuRoutes }}
        location={{ pathname: location.pathname }}
        menuItemRender={(item, dom) => (
          <a
            onClick={() => {
              if (item.path) navigate(item.path);
            }}
          >
            {dom}
          </a>
        )}
        headerRender={() => (
          <div
            style={{
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'flex-end',
              height: '100%',
              paddingRight: 24,
            }}
          >
            <Dropdown
              menu={{
                items: [
                  {
                    key: 'profile',
                    icon: <SettingOutlined />,
                    label: '个人设置',
                    onClick: () => navigate('/profile'),
                  },
                  { type: 'divider' },
                  {
                    key: 'logout',
                    icon: <LogoutOutlined />,
                    label: '退出登录',
                    onClick: handleLogout,
                  },
                ],
              }}
            >
              <Space style={{ cursor: 'pointer' }}>
                <Avatar size={28} icon={<UserOutlined />} />
                <Text>{nickname}</Text>
              </Space>
            </Dropdown>
          </div>
        )}
      >
        <Outlet />
      </ProLayout>
    </ConfigProvider>
  );
}
